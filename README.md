# Smart Library — Hệ thống quản lý thư viện bằng thẻ thông minh (Prototype Android)

Ứng dụng Android native (Java + XML) mô phỏng hệ thống thư viện dùng thẻ thông minh, giao diện dựng theo thiết kế
`Smart Library Prototype.dc.html` trên Claude Design (bản sao lưu ở `design/prototype.dc.html`).

> **CHẾ ĐỘ DEMO** — mọi dữ liệu đến từ Mock Repository mô phỏng phản hồi REST của Backend Spring Boot.
> Ứng dụng **không** kết nối thẻ thật, không dùng NFC, không tạo hay phân tích APDU.

## Kiến trúc

```
Android App ──REST/JSON──▶ Spring Boot Backend ──▶ MySQL
                                   └─▶ CardGateway / VirtualCardManager ──APDU──▶ Java Card Simulator
```

| Lớp | Thư mục | Vai trò |
|---|---|---|
| UI | `ui/` (auth, admin, student, common, components) | Fragment + XML, View Binding, Material 3 |
| ViewModel | `viewmodel/` | LiveData, trạng thái bận, kết quả giao dịch một lần (`Event`) |
| Repository | `repository/` | 8 interface; `mock/` (mặc định) và `remote/` (Retrofit mẫu) |
| Mạng | `network/` | `ApiService`, `ApiClient`, DTO; bật bằng `ApiConfig.USE_MOCK = false` |
| Demo backend | `demo/` | `MockBackend` (nghiệp vụ), `LibraryRules` (luật thuần), `DemoDataStore` (kho dùng chung), `DemoSeeder` |
| Điều hướng | `navigation/`, `res/navigation/nav_graph.xml` | Một Activity, Navigation Component, `RoleGuard` theo đối số `access` |

## Chạy dự án

1. Mở thư mục này bằng Android Studio (AGP 8.13, compileSdk 36, minSdk 24, JDK 17+).
2. Chạy cấu hình `app` trên emulator hoặc máy thật.
3. Kiểm thử luật nghiệp vụ: `./gradlew testDebugUnitTest`.

## Tài khoản demo

| Vai trò | Mã đăng nhập | Mật khẩu |
|---|---|---|
| Sinh viên (USER) | `20215123` (Nguyễn Minh Anh) | `matkhau123` |
| Thủ thư (ADMIN) | `TT-0042` (Trần Thu Hương) | `matkhau123` |

PIN demo của mọi thẻ: **1234** · PUK demo: **12345678**. Các giá trị này chỉ dùng cho demo.
Trong kho dữ liệu chúng được lưu dạng băm SHA-256, không ghi log.

## Thẻ demo

| Thẻ | Chủ thẻ | Tình huống |
|---|---|---|
| SLC-0821-4471 | Nguyễn Minh Anh | Thẻ bình thường, 3 sách đang mượn, nợ 4.000đ, có 1 giao dịch chờ đối soát |
| SLC-0733-1029 | Trần Quốc Bảo | Sách quá hạn hơn 6 ngày, nợ 62.000đ (> 50.000đ, bị chặn mượn), **lệch bộ đếm** |
| SLC-0912-5530 | Lê Thu Hà | **Khóa PIN** → mở khóa bằng PUK |
| SLC-0650-2284 | Phạm Đức Long | Thẻ **không phản hồi** khi cắm vào đầu đọc ảo |
| SLC-0544-7812 | Hoàng Gia Huy | Đang mượn **đủ 5 cuốn** |
| SLC-0402-3317 | Vũ Thị Mai | **Hết hạn** → gia hạn bằng PUK |
| SLC-0388-9046 | Đặng Văn Nam | **Đã thu hồi** |
| SLC-1125-0193 / 0194 | — | **Thẻ trắng** để phát hành |

## Kịch bản demo gợi ý

1. **Thủ thư → Đầu đọc**: chọn thẻ Minh Anh. Thẻ trượt vào khe (MotionLayout), LED nhấp nháy, rồi hiện CONNECTED.
   Ban đầu chỉ có **GET_STATUS** (CardID, vòng đời, lần thử PIN/PUK) và tra cứu **MySQL** (họ tên, MSSV).
   Bấm **"Xác thực PIN để xem dữ liệu trên thẻ"** → nhập PIN → mới hiện sách đang mượn, số dư, nợ, hồ sơ mã hóa.
2. **Mượn sách**: chọn bản sao → kiểm tra 6 điều kiện → nhập PIN (thử sai để thấy hiệu ứng lắc) → xác nhận → biên lai, bộ đếm 0127 → 0128.
3. **Đăng xuất → Sinh viên**: trang chủ hiện "Đang mượn 4/5" và sách mới (dữ liệu dùng chung).
4. **Trả sách** với thẻ Trần Quốc Bảo, sách *Tắt đèn*: quá hạn 6 ngày 10 giờ, làm tròn lên 7 ngày → phạt 14.000đ, trừ vào số dư trước.
5. **Nạp tiền / Thanh toán phạt**: thử nạp vượt 5.000.000đ để xem thông báo từ chối.
6. **Thẻ Lê Thu Hà → Mở khóa PUK**; nhập sai PUK 5 lần thì thẻ bị hủy.
7. **Chi tiết thẻ → Gia hạn**: chọn hạn mới (hạn phải sau hạn hiện tại) → thủ thư nhập **PUK 8 số** (không cần PIN) → xác nhận.
8. **Chi tiết thẻ → Cập nhật ảnh**: chọn ảnh (JPG/PNG ≤ 2 MB) hoặc "Dùng ảnh mẫu" / "Ảnh khó nén". Ứng dụng cắt 3×4,
   thu nhỏ 120×160 → 96×128 và nén JPEG lặp (q 0.95 → 0.35) cho tới khi **số byte thực tế ≤ 3.072 B**; không đạt thì báo lỗi.
9. **Trung tâm đối soát → Lệch bộ đếm → Kiểm tra lại**: hệ thống giữ nguyên chênh lệch, không tự sửa.
10. **Cài đặt → "Mất phản hồi ở giao dịch ghi kế tiếp"**: giao dịch kế tiếp chuyển sang trạng thái chờ đối soát; "Kiểm tra lại" sẽ xác nhận nhờ lịch sử lưu trên thẻ.
11. **Cài đặt → Đặt lại dữ liệu demo**.

## Ghi chú

- Thiết kế gốc chỉ có giao diện sáng, nên ứng dụng không làm dark mode.
- Gia hạn thẻ dùng **PUK do thủ thư nhập**, đúng như thiết kế mới; PUK không được lưu hay ghi log.
- Màn hình sinh viên chỉ dùng dữ liệu Backend/MySQL đã đồng bộ, không yêu cầu PIN.
- "Kiểm tra lại" ở Trung tâm đối soát thay cho nút
  "Đồng bộ theo thẻ" của thiết kế, vì hệ thống không được tự điều chỉnh số liệu.
- Hiện chỉ có `RemoteBookRepository` được viết đầy đủ với Retrofit. Các repository khác cần viết theo cùng khuôn mẫu
  khi tích hợp Backend thật.
