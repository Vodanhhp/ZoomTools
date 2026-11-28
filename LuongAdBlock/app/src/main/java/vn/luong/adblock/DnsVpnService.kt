package vn.luong.adblock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

/** Experimental IPv4 DNS-only VPN. */
class DnsVpnService : VpnService() {
    companion object {
        const val ACTION_START = "vn.luong.adblock.START"
        const val ACTION_STOP = "vn.luong.adblock.STOP"
        private const val CHANNEL_ID = "luong_adblock_vpn"
        private const val NOTIFICATION_ID = 4101
    }
    private var tun: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private val blocked = setOf("doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adform.net", "taboola.com", "outbrain.com", "app-measurement.com")

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()
            ACTION_START -> startVpn()
        }
        return START_NOT_STICKY
    }

    private fun startVpn() {
        if (running.get()) return
        try {
            createNotificationChannel()
            startForeground(NOTIFICATION_ID, buildNotification())
            tun = Builder().setSession("Luong AdBlock")
                .addAddress("10.77.0.1", 32)
                .addDnsServer("10.77.0.2")
                .addRoute("10.77.0.2", 32)
                .setMtu(1500).establish()
            val fd = tun ?: run { stopVpn(); return }
            running.set(true)
            Thread({ packetLoop(fd) }, "LuongAdBlock-DNS").start()
        } catch (_: Exception) { stopVpn() }
    }

    private fun packetLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)
        while (running.get()) {
            try {
                val length = input.read(buffer)
                if (length <= 0) continue
                val parsed = parseDns(buffer.copyOf(length)) ?: continue
                if (parsed.dstPort != 53 || parsed.srcPort == 0) continue
                val domain = readQName(parsed.payload)
                val shouldBlock = domain != null && blocked.any { domain == it || domain.endsWith(".$it") }
                val answer = if (shouldBlock) blockedAnswer(parsed.payload) else forwardDns(parsed.payload)
                if (answer != null) {
                    output.write(buildUdpIp(answer, parsed.dstIp, parsed.srcIp, 53, parsed.srcPort))
                    output.flush()
                    if (shouldBlock) incrementBlockedCount()
                }
            } catch (_: Exception) { if (!running.get()) break }
        }
        try { input.close() } catch (_: Exception) {}
        try { output.close() } catch (_: Exception) {}
    }

    private data class DnsPacket(val payload: ByteArray, val srcIp: ByteArray, val dstIp: ByteArray, val srcPort: Int, val dstPort: Int)

    private fun parseDns(packet: ByteArray): DnsPacket? {
        if (packet.size < 28 || (packet[0].toInt() ushr 4 and 0xF) != 4 || (packet[9].toInt() and 0xFF) != 17) return null
        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (packet.size < headerLength + 8) return null
        val source = packet.copyOfRange(12, 16)
        val destination = packet.copyOfRange(16, 20)
        val sourcePort = u16(packet, headerLength)
        val destinationPort = u16(packet, headerLength + 2)
        val udpLength = u16(packet, headerLength + 4)
        if (udpLength < 8 || packet.size < headerLength + udpLength) return null
        return DnsPacket(packet.copyOfRange(headerLength + 8, headerLength + udpLength), source, destination, sourcePort, destinationPort)
    }

    private fun readQName(dns: ByteArray): String? {
        if (dns.size < 17) return null
        var index = 12
        val labels = mutableListOf<String>()
        while (index < dns.size) {
            val length = dns[index++].toInt() and 0xFF
            if (length == 0) break
            if (length > 63 || index + length > dns.size) return null
            labels.add(String(dns, index, length, Charsets.US_ASCII).lowercase())
            index += length
        }
        return if (labels.isEmpty()) null else labels.joinToString(".")
    }

    private fun blockedAnswer(query: ByteArray): ByteArray {
        val response = query.copyOf()
        if (response.size >= 12) {
            response[2] = 0x81.toByte(); response[3] = 0x83.toByte()
            for (i in 6..11) response[i] = 0
        }
        return response
    }

    private fun forwardDns(query: ByteArray): ByteArray? {
        return try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 3000
                protect(socket)
                val address = InetAddress.getByName("1.1.1.1")
                socket.send(DatagramPacket(query, query.size, address, 53))
                val buffer = ByteArray(4096)
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                buffer.copyOf(packet.length)
            }
        } catch (_: Exception) { null }
    }

    private fun buildUdpIp(data: ByteArray, sourceIp: ByteArray, destinationIp: ByteArray, sourcePort: Int, destinationPort: Int): ByteArray {
        val output = ByteArray(20 + 8 + data.size)
        output[0] = 0x45; put16(output, 2, output.size); output[8] = 64; output[9] = 17
        System.arraycopy(sourceIp, 0, output, 12, 4); System.arraycopy(destinationIp, 0, output, 16, 4)
        val udpOffset = 20
        put16(output, udpOffset, sourcePort); put16(output, udpOffset + 2, destinationPort)
        put16(output, udpOffset + 4, 8 + data.size)
        System.arraycopy(data, 0, output, udpOffset + 8, data.size)
        put16(output, 10, checksum(output, 0, 20)); put16(output, udpOffset + 6, 0)
        return output
    }

    private fun checksum(bytes: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L; var index = offset
        while (index < offset + length - 1) {
            sum += ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)
            index += 2
        }
        if (index < offset + length) sum += (bytes[index].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private fun u16(bytes: ByteArray, index: Int) = ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)
    private fun put16(bytes: ByteArray, index: Int, value: Int) { bytes[index] = (value shr 8).toByte(); bytes[index + 1] = value.toByte() }
    private fun incrementBlockedCount() {
        val prefs = getSharedPreferences("adblock", MODE_PRIVATE)
        prefs.edit().putLong("blocked_count", prefs.getLong("blocked_count", 0) + 1).apply()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Luong AdBlock", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID).setContentTitle("Luong AdBlock đang bảo vệ")
                .setContentText("Đang lọc truy vấn DNS").setSmallIcon(android.R.drawable.ic_secure)
                .setContentIntent(openApp).setOngoing(true).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("Luong AdBlock đang bảo vệ")
                .setContentText("Đang lọc truy vấn DNS").setSmallIcon(android.R.drawable.ic_secure)
                .setContentIntent(openApp).setOngoing(true).build()
        }
    }

    private fun stopVpn() {
        running.set(false)
        try { tun?.close() } catch (_: Exception) {}
        tun = null
        stopForeground(true)
        stopSelf()
    }
    override fun onDestroy() { stopVpn(); super.onDestroy() }
}
