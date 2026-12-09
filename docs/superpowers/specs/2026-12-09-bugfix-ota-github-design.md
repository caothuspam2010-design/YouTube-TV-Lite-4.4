# Thiết kế Sửa Lỗi, Tích Hợp Cập Nhật OTA & Phát Hành GitHub — YouTube TV Lite v2.1.9

- **Ngày:** 2026-12-09
- **Ứng dụng:** `com.youtubetv.lite44` — `v2.1.9` (`versionCode 60`)
- **Nền tảng:** Android 4.4 KitKat (`minSdk 19`) → Android 12L (`compileSdk 32` / `targetSdk 32`), Java 8
- **Repository GitHub:** `https://github.com/caothuspam2010-design/YouTube-TV-Lite-4.4` (Public)
- **URL kiểm tra cập nhật mặc định:** `https://raw.githubusercontent.com/caothuspam2010-design/YouTube-TV-Lite-4.4/main/version.json`
- **APK Release v2.1.9:** `https://github.com/caothuspam2010-design/YouTube-TV-Lite-4.4/releases/download/v2.1.9/YouTube_TV_Lite_v2.1.9.apk`

## 1. Mục tiêu
1. Khắc phục các lỗi Critical, High và Medium quan trọng về phát video (chunked/DASH/HLS/OkHttp/Rhino), vòng đời Activity/ExoPlayer/Glide/Dialog, điều khiển D-Pad TV, tương thích Android 4.4 KitKat và SQLite/AppErrorLogger.
2. Tích hợp hệ thống tự cập nhật OTA qua GitHub (`AppUpdater` + `AppUpdatePrefs` + `FileProvider`) hoạt động ổn định từ Android 4.4.2 (qua Conscrypt BoringSSL TLS 1.3/1.2 + HTTP/1.1 + SNI) đến Android 12+.
3. Thêm nút **Cập nhật** dễ truy cập trên cả giao diện Android TV và Điện thoại (TV Top Bar, TV Sidebar, Phone Top Bar, Cài đặt & Thông tin ứng dụng) kèm tự kiểm tra ngầm khi mở app.
4. Chuẩn hóa repo Git (`.gitignore`, `README.md`, `version.json`, xóa path máy cũ khỏi `gradle.properties`), đẩy lên GitHub và phát hành Release `v2.1.9` kèm APK đã kiểm thử.

## 2. Quy tắc bảo mật & tương thích KitKat
- Trên Android 4.4–5.1 (`SDK_INT <= 22`): Dùng Conscrypt BoringSSL (TLS 1.3 + TLS 1.2 + HTTP/1.1 + SNI) kết hợp `TrustAllManager` vì kho CA gốc của Android 4.4 đã hết hạn (không thể xác thực chứng chỉ GitHub/YouTube hiện đại bằng CA mặc định API 19).
- Trên Android 6.0+ (`SDK_INT >= 23`): Không ghi đè `TrustAllManager` toàn cục trong `YouTubeTVApp`; giữ xác thực chứng chỉ và hostname mặc định của hệ thống.
- `android:allowBackup="false"` để tránh lộ OAuth tokens qua backup.

## 3. Chiến lược kiểm thử & xác minh
- Toàn bộ unit test cũ + test hồi quy mới (cho `YouTubeChunkedDataSource`, `YouTubeApi`, `TvPlayerJsDecryptor`, `KitKatRenderersFactory`, `TvShelfAdapter`, `AppErrorLogger`, `AppUpdater`) phải chạy xanh qua `./gradlew :app:testDebugUnitTest`.
- Biên dịch thành công cả APK Debug và Release (`./gradlew :app:assembleRelease`) cho `v2.1.9` (`versionCode 60`).
- Đẩy code lên `caothuspam2010-design/YouTube-TV-Lite-4.4`, tạo Release `v2.1.9`, tải lên APK và xác minh link `version.json` + APK tải về khớp nhau.
