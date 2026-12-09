# YouTube TV Lite (Android 4.4 KitKat+)

Ứng dụng xem YouTube không quảng cáo, siêu nhẹ dành riêng cho **Android TV Box / Smart TV chạy Android 4.4 KitKat (API 19)** và tự động thích ứng giao diện trên **Điện thoại / Máy tính bảng (Android 4.4 → Android 12+)**.

## Tính năng nổi bật
- **Tương thích Android 4.4 KitKat (minSdk 19):** Tích hợp **Conscrypt BoringSSL (TLS 1.3 + TLS 1.2 + SNI + HTTP/1.1)**, ExoPlayer `2.17.1` cùng `KitKatRenderersFactory` tối ưu bộ giải mã phần cứng H.264/AVC.
- **Giao diện thích ứng TV & Điện thoại (Adaptive Dual-UI):**
  - Trên **Android TV / Landscape:** Bố cục kệ ngang kiểu SmartTube, thanh điều hướng trái mở rộng, điều khiển Remote D-Pad đầy đủ và bàn phím ảo TV.
  - Trên **Điện thoại (Portrait):** Top Header Bar, Bottom Navigation Bar, trình phát 16:9 gắn đầu màn hình và danh sách video liên quan cuộn dọc.
- **Chặn quảng cáo 100% & Chế độ Siêu nhẹ (Ultra-Lite):** Tối ưu RAM cho TV Box 512MB–1GB, hỗ trợ Live HLS, Phụ đề (CC), Yêu thích, Lịch sử xem, Hẹn giờ tắt (Sleep Timer) và Nhật ký lỗi.
- **Tự động cập nhật OTA qua GitHub:**
  - Nút **Cập nhật** ngay trên Header TV, Sidebar TV, Top Bar Điện thoại và trong Cài đặt / Thông tin ứng dụng.
  - Tự động kiểm tra `version.json`, tải APK có thanh tiến trình, kiểm tra tính toàn vẹn tệp APK và hỗ trợ cài đặt mượt mà từ Android 4.4 (API 19) đến Android 12+ (`FileProvider` + `REQUEST_INSTALL_PACKAGES`).

## Tải về APK
Tải bản phát hành mới nhất tại mục [Releases](https://github.com/caothuspam2010-design/YouTube-TV-Lite-4.4/releases).

## Hướng dẫn biên dịch (Build)
1. Cài đặt **JDK 11** và **Android SDK (API 32)**.
2. Tạo tệp `local.properties` trỏ đến thư mục Android SDK của máy (`sdk.dir=...`).
3. Chạy kiểm thử và đóng gói APK:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleRelease
   ```
   Tệp APK đầu ra sẽ được sao chép ra thư mục gốc với tên `YouTube_TV_Lite_v<versionName>.apk`.
