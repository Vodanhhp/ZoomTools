package vn.luong.adblock

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Typeface
import android.graphics.Color

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var count: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 32)
            setBackgroundColor(Color.rgb(246, 249, 247))
        }
        val title = TextView(this).apply {
            text = "LUONG ADBLOCK"; textSize = 25f
            setTextColor(Color.rgb(18, 59, 43))
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Bảo vệ đang tắt"; textSize = 18f
            gravity = Gravity.CENTER; setPadding(0, 28, 0, 12)
        }
        count = TextView(this).apply {
            textSize = 15f; gravity = Gravity.CENTER
            setTextColor(Color.DKGRAY); setPadding(0, 0, 0, 24)
        }
        val start = Button(this).apply {
            text = "BẬT CHẶN QUẢNG CÁO"; setOnClickListener { requestVpn() }
        }
        val stop = Button(this).apply {
            text = "TẮT BẢO VỆ"
            setOnClickListener {
                startService(Intent(this@MainActivity, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
                status.text = "Bảo vệ đã tắt"
            }
        }
        val note = TextView(this).apply {
            text = "Lọc quảng cáo qua DNS. Không cần root. Một số quảng cáo như YouTube, Facebook và TikTok vẫn có thể xuất hiện. Nếu mạng gặp lỗi, hãy tắt bảo vệ."
            textSize = 14f; setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER; setPadding(0, 30, 0, 0)
        }
        root.addView(title); root.addView(status); root.addView(count)
        root.addView(start); root.addView(stop); root.addView(note)
        setContentView(root)
        refreshCount()
    }

    override fun onResume() { super.onResume(); refreshCount() }

    private fun refreshCount() {
        val total = getSharedPreferences("adblock", MODE_PRIVATE).getLong("blocked_count", 0)
        count.text = "Tên miền bị chặn: $total"
    }

    private fun requestVpn() {
        val intent = VpnService.prepare(this)
        if (intent != null) startActivityForResult(intent, 77) else onActivityResult(77, RESULT_OK, null)
    }

    @Deprecated("Deprecated by Android; retained for compatibility with Android 12")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK) {
            startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_START))
            status.text = "Đang khởi động bảo vệ…"
        }
    }
}
