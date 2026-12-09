# Thiết kế Giao diện Thích ứng Đa nền tảng (Điện thoại & Android TV) cho YouTube TV Lite

- **Dự án**: YouTube TV Lite (Android 4.4 KitKat - minSdk 19)
- **Tác giả**: Antigravity Pair-Programming Assistant
- **Ngày**: 10/11/2026
- **Trạng thái**: Chờ phê duyệt (Pending Approval)

---

## 1. Mục đích & Bối cảnh (Intent & Why)

Ứng dụng **YouTube TV Lite** ban đầu được thiết kế chuyên biệt cho Android TV Box và Smart TV cấu hình thấp (Android 4.4 KitKat, RAM 512MB-1GB). Giao diện hiện tại cố định chiều ngang với thanh Sidebar bên trái (Navigation Rail 68dp) và màn hình phát video cố định `sensorLandscape`.

Khi người dùng cài đặt ứng dụng trên **Điện thoại di động (Smartphone) hoặc Máy tính bảng (Tablet)**:
- Thanh Sidebar bên trái chiếm mất 20% chiều ngang màn hình dọc, làm danh sách video bị bóp méo, khó cuộn chạm.
- Trình phát video bắt buộc phải xoay ngang toàn màn hình, không thể vừa xem video ở nửa trên vừa đọc thông tin và xem danh sách video liên quan ở nửa dưới (trải nghiệm tiêu chuẩn của ứng dụng YouTube điện thoại).
- Cần một giao diện **thích ứng thông minh (Adaptive Dual-UI)**: Tự động tối ưu trải nghiệm cho điện thoại (cảm ứng, màn hình dọc, thanh Bottom Navigation) trong khi vẫn giữ nguyên vẹn 100% trải nghiệm và điều khiển Remote D-Pad mượt mà trên Android TV.

---

## 2. Mục tiêu (Goals, Non-Goals, Anti-Goals)

### Mục tiêu chính (Goals):
1. **Tự động nhận diện thiết bị & hướng màn hình**:
   - Nhận diện Android TV / Box (màn hình TV 16:9, điều khiển Remote D-Pad) vs Điện thoại / Tablet (màn hình cảm ứng).
   - Tự động thay đổi layout khi xoay màn hình (Dọc - Portrait vs Ngang - Landscape).
2. **Giao diện Trang chủ Điện thoại (`MainActivity`)**:
   - Khi ở chiều dọc: Ẩn thanh Sidebar bên trái.
   - Thêm **Top Header Bar**: Logo YouTube Lite, nút 🔍 Tìm kiếm, nút ⚙ Cài đặt.
   - Giữ thanh danh mục trượt ngang (`rvCategories`).
   - Lưới video (`rvVideos`): Hiển thị 1 cột (thẻ video lớn chuẩn YouTube Mobile) hoặc 2 cột tùy độ rộng màn hình.
   - Thêm **Bottom Navigation Bar** tiện lợi cho ngón cái: *Trang chủ*, *Thịnh hành*, *Yêu thích*, *Lịch sử*.
3. **Giao diện Trình phát Điện thoại (`PlayerActivity`)**:
   - Cho phép phát video ở chiều dọc (Portrait):
     - Khung video 16:9 ở phần trên màn hình (~220dp).
     - Phía dưới là thông tin video: Tiêu đề, Kênh, nút Thao tác nhanh (Thích, Độ phân giải, Tốc độ, Phụ đề, Hẹn giờ tắt) và danh sách Video đề xuất cuộn dọc.
     - Nút Phóng to toàn màn hình (⛶ Fullscreen) hoặc tự động xoay ngang khi xoay điện thoại.
   - Khi ở chiều ngang (Landscape) hoặc trên TV: Video tràn viền 100% Fullscreen với HUD điều khiển đầy đủ.
4. **Bảo tồn 100% tính năng trên Android TV**:
   - Trên TV, giữ nguyên 100% thanh Sidebar bung nở khi focus sang trái, điều khiển D-Pad remote, hiệu ứng Focus Glow và player fullscreen.
5. **Tương thích Android 4.4 KitKat (API 19)**:
   - Không dùng thư viện AndroidX Navigation hay Fragment phức tạp gây crash trên KitKat. Tận dụng XML layout responsive, ConstraintLayout/LinearLayout và View Visibility chuyển đổi tức thì không tốn RAM.

### Phi mục tiêu (Non-Goals):
- Không thêm tính năng bình luận (Comments) hay đăng nhập tài khoản Google (để giữ app siêu nhẹ, bảo mật và không bị chặn).
- Không làm gián đoạn luồng stream DASH/OkHttp đã ổn định ở phiên bản v1.8.3.

### Chống mục tiêu (Anti-Goals):
- Tuyệt đối không làm hỏng trải nghiệm Remote D-Pad trên Android TV (không làm mất viền focus, không làm lag khi bấm phím điều hướng).
- Không làm tăng dung lượng RAM (duy trì mức tiêu thụ RAM < 35MB).

---

## 3. Các phương án kiến trúc đã cân nhắc (Approaches)

### Phương án 1: Giao diện thích ứng thông minh (Adaptive Responsive Dual-UI) — *ĐƯỢC CHỌN*
- **Nguyên lý**: Ứng dụng tự động kiểm tra `DeviceUtils.isTv(context)` và `DeviceUtils.isPortrait(context)`.
  - Trên TV hoặc màn hình ngang rộng: Kích hoạt bố cục Navigation Rail bên trái, Grid 3-4 cột, Player Fullscreen.
  - Trên Phone màn hình dọc: Kích hoạt Top Bar + Bottom Navigation, Grid 1-2 cột, Player Docked 16:9 + Danh sách liên quan cuộn dọc.
- **Ưu điểm**: Người dùng không cần cấu hình thủ công; cài trên TV thì ra giao diện TV, cài trên điện thoại thì tự động thành giao diện điện thoại; xoay ngang tự động toàn màn hình.
- **Nhược điểm**: Cần thiết kế bố cục layout linh hoạt để chuyển đổi trạng thái mượt mà.

### Phương án 2: Tùy chọn chuyển đổi thủ công trong Cài đặt (Manual Mode Switch)
- **Nguyên lý**: Thêm công tắc trong Settings: "Chế độ TV" / "Chế độ Điện thoại".
- **Nhược điểm**: Bất tiện cho người dùng, người dùng cài trên điện thoại lần đầu sẽ thấy giao diện TV méo mó trước khi kịp tìm vào Settings để đổi.

---

## 4. Chi tiết thiết kế giao diện (UI / UX Specifications)

### 4.1. Bản phác thảo giao diện trên Điện thoại (Phone Portrait Wireframes)

#### [A] Trang chủ điện thoại (MainActivity - Portrait):
```
+------------------------------------------+
| ▶ YouTube Lite           [🔍]  [⚙]        | <- Top Header Bar
+------------------------------------------+
| [ Tất cả ] [ Âm nhạc ] [ Tin tức ] [ Game ]| <- Category Chips (Ngang)
+------------------------------------------+
| +--------------------------------------+ |
| |                                      | |
| |            THUMBNAIL 16:9            | |
| |                                [12:34] | |
| +--------------------------------------+ |
| [Logo] Tiêu đề video hiển thị rõ ràng     |
|        Tên kênh • 1,2 Tr lượt xem • 2 ngày| <- Video Card 1 cột
+------------------------------------------+
| +--------------------------------------+ |
| |            THUMBNAIL 16:9            | |
| +--------------------------------------+ |
| [Logo] Tiêu đề video tiếp theo...        |
+------------------------------------------+
|   🏠          🔥          ❤️          🕒  |
| Trang chủ  Thịnh hành  Yêu thích  Lịch sử | <- Bottom Navigation Bar
+------------------------------------------+
```

#### [B] Trình phát trên điện thoại (PlayerActivity - Portrait):
```
+------------------------------------------+
| +--------------------------------------+ |
| |                                      | |
| |         VIDEO PLAYER (16:9)          | |
| |                                      | |
| | [▶/⏸]              [10:15 / 24:30] [⛶]| | <- Docked Player (~220dp)
| +--------------------------------------+ |
+------------------------------------------+
| Tiêu đề video đầy đủ (2 dòng)            |
| Kênh: Sơn Tùng M-TP • Đã đăng ký         |
|                                          |
| [❤️ Thích]  [⚙ 720p]  [⚡ 1.0x]  [💬 CC]  | <- Hàng nút tương tác
+------------------------------------------+
| Video liên quan                          |
| +--------+  Tiêu đề video liên quan 1    |
| | THUMB  |  Tên kênh • 345 N lượt xem    |
| +--------+                               |
| +--------+  Tiêu đề video liên quan 2    |
| | THUMB  |  Tên kênh • 120 N lượt xem    |
| +--------+                               |
+------------------------------------------+
```

#### [C] Khi xoay ngang điện thoại (hoặc chạy trên Android TV):
- Video tự động bung ra **100% Fullscreen** (không viền).
- HUD điều khiển nổi mờ (Top clock, Center controls, Seekbar, Bottom carousel) hiển thị khi chạm vào màn hình hoặc bấm phím remote, tự ẩn sau 5 giây.

---

## 5. Các thành phần kỹ thuật cần thực hiện (Component Changes)

### 1. Module nhận diện thiết bị (`DeviceUtils.java`):
```java
public class DeviceUtils {
    public static boolean isTv(Context context);
    public static boolean isPortrait(Context context);
    public static boolean isPhonePortrait(Context context);
    public static int getOptimalGridSpan(Context context);
}
```

### 2. Cập nhật `AndroidManifest.xml`:
- Đổi `PlayerActivity`: `android:screenOrientation="sensor"` (thay vì cố định `sensorLandscape`).
- Bổ sung cấu hình `android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden"` để xử lý xoay màn hình tức thì mà không load lại video.

### 3. Cập nhật `activity_main.xml` & `MainActivity.java`:
- Tích hợp **Top Header Bar** (dành cho Phone Portrait): Ẩn trên TV, hiện trên Phone dọc.
- Tích hợp **Bottom Navigation Bar** (dành cho Phone Portrait): Ẩn trên TV, hiện trên Phone dọc.
- `layoutSidebar` (Navigation Rail): Hiện trên TV/Landscape, ẩn trên Phone Portrait.
- `rvVideos` `GridLayoutManager`: Tự động gán 1 cột (Phone dọc), 2 cột (Phone ngang/Tablet nhỏ), 3-4 cột (Android TV).

### 4. Cập nhật `activity_player.xml` & `PlayerActivity.java`:
- Chế độ Portrait: Khung `playerView` neo trên đầu với tỉ lệ 16:9, phía dưới là `NestedScrollView` chứa tiêu đề, kênh, nút bấm (Thích, Chất lượng, Tốc độ, Phụ đề, Hẹn giờ) và `rvRelatedVideos` dạng dọc.
- Chế độ Landscape: Khung `playerView` match_parent toàn màn hình, các overlay HUD hiển thị nổi lên trên.
- Nút phóng to / thu nhỏ `btnFullscreenToggle`: Bấm để chuyển đổi nhanh giữa Portrait và Landscape.

---

## 6. Kế hoạch xác minh & kiểm thử (Verification Plan)
1. **Kiểm thử giao diện trên Điện thoại dọc (Portrait)**:
   - Mở app trên điện thoại ở chiều dọc: Kiểm tra xem thanh sidebar có ẩn đi không, Bottom Navigation có xuất hiện ở dưới đáy không.
   - Thử bấm các tab: Trang chủ, Thịnh hành, Yêu thích, Lịch sử.
   - Mở 1 video: Video phát ở nửa trên, cuộn danh sách video liên quan ở nửa dưới.
2. **Kiểm thử xoay ngang (Landscape)**:
   - Xoay ngang điện thoại hoặc bấm nút Phóng to: Video phóng to 100% toàn màn hình, chạm màn hình hiện HUD.
3. **Kiểm thử trên Android TV (Hộp TV / Smart TV)**:
   - Mở app trên Android TV: Đảm bảo Sidebar bên trái vẫn hoạt động đầy đủ, Remote D-Pad điều hướng mượt mà, hiệu ứng viền sáng (Focus Glow) nguyên vẹn.
4. **Biên dịch APK**:
   - Nâng phiên bản `v1.9.0` (versionCode 31), build và kiểm tra APK hoàn chỉnh.

