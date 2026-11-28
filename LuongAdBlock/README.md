# Luong AdBlock 1.0 — bản thử nghiệm

Ứng dụng Android lọc quảng cáo bằng DNS qua Android VpnService, không yêu cầu root.

## Tình trạng

Đây là prototype cần build và kiểm thử trên thiết bị thật, chưa phải bản phát hành ổn định. Không cài trên máy chính cho đến khi workflow build thành công và đã kiểm thử kết nối mạng.

## Tính năng hiện có

- Bật/tắt VPN lọc DNS.
- Chặn một danh sách tên miền quảng cáo nhỏ tích hợp sẵn.
- Chuyển tiếp DNS không bị chặn tới Cloudflare DNS (1.1.1.1).
- Hiển thị số lượt truy vấn tên miền bị chặn (bộ đếm lưu cục bộ).

## Giới hạn quan trọng

- Chỉ xử lý DNS UDP IPv4; chưa lọc IPv6, DNS-over-HTTPS hoặc DNS-over-TLS.
- Danh sách chặn còn nhỏ, không thể chặn mọi quảng cáo.
- Quảng cáo YouTube, Facebook, TikTok có thể vẫn xuất hiện.
- Khi bật VPN, Android có thể dùng VPN này thay cho VPN khác.
- Nếu mạng lỗi, mở ứng dụng và tắt bảo vệ.
- Chưa tự khởi động lại sau khi reboot; chưa có bộ lọc theo danh sách tải từ xa.

## Biên dịch

GitHub Actions workflow "Build Luong AdBlock APK" build file app-debug.apk. Đây là APK debug để thử nghiệm, không phải bản phát hành Play Store.

## Cài đặt trên OPPO Reno5

Chỉ cài khi build thành công. Cho phép cài ứng dụng từ nguồn bạn dùng để tải APK. Khi mở app, nhấn BẬT CHẶN QUẢNG CÁO và chấp nhận yêu cầu kết nối VPN của Android. Để ngừng lọc, nhấn TẮT BẢO VỆ.
