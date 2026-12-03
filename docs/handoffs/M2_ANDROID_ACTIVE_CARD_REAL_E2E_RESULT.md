# M2B.2 — ANDROID REAL E2E: VERIFY_PIN / GET_INFO (thẻ ACTIVE trên JCIDE)

> **Ngày:** 2026-12-03, 19:53–20:21 (ICT). **Tác giả:** Android Agent. **Nhánh:** `feature/m2a-android-card-issuance-prep`.
> **Kết luận M2B.2: PASS.** Đã chạy thật trên Emulator qua Backend thật PID 221996 (`6ca55a2`), PC/SC và JCIDE: ADMIN login → Đầu đọc → Insert → VERIFY_PIN → GET_INFO → Eject.
> **Không** gửi ISSUE_CARD, không có APDU ghi, không reset JCIDE, không sửa MySQL, không thử PIN sai.
> PIN fixture được dùng **đúng một lần**, không in, không lưu, không chụp.

## 1. Backend đã kết nối

| Mục | Giá trị |
|---|---|
| Báo cáo đầu vào | `SmartLibrary/docs/handoffs/M2_BACKEND_ACTIVE_CARD_REAL_REST_RESULT.md` (M2B.1 PASS), contract `REST_API_CONTRACT_M2_APPROVED.md` v1.0 |
| Backend | **PID 221996**, bản `6ca55a2` (theo `logs/backend-dev.pid` và báo cáo M2B.1). Chỉ một tiến trình LISTEN `0.0.0.0:8080` / `[::]:8080`. Không khởi động instance khác |
| Reader trước test | Log: phiên cuối của Backend đóng lúc 19:36:51, số phiên opened/closed cân bằng. Người dùng xác nhận Applet Agent/probe đã bàn giao reader ("Đã bàn giao, chạy ngay") |
| PIN fixture | `C:\Users\Acer\.smartlib-card-fixture.env` (ngoài repo), biến `CARD_FIXTURE_PIN`. Script nạp file trong một subshell, tap phím số trên PinPad theo toạ độ (stdout bị bỏ), rồi xoá biến. Giá trị **không** xuất hiện trong output, log, source, Git hay báo cáo |
| Tài khoản | ADMIN `dev.admin` từ `C:\Users\Acer\.smartlib-e2e.env` (không in) |

## 2. Emulator và APK

| Mục | Giá trị |
|---|---|
| Emulator | AVD `Pixel_4_XL` (Android 13), `emulator-5554`, headless `-memory 1536 -gpu swiftshader_indirect -no-snapshot-save` |
| Host RAM | Trống khoảng 1,27 GB / 16 GB lúc bắt đầu. Có **một** lần "System UI isn't responding" ngay khi mở app; chọn "Close app" (SystemUI khởi động lại), không ảnh hưởng app (§9) |
| APK chạy E2E | `app-debug.apk` build từ HEAD `be6b662` (code `50290a6`). BuildConfig: `API_BASE_URL=http://10.0.2.2:8080/`, `REMOTE_AUTH/STUDENTS/CARD_SESSION/CARD_PIN/CARD_ISSUE = true` |
| APK sau sửa lỗi | Thêm sửa dòng "Tự đóng khi không dùng" (§9 BUG-1), cài lại lúc ~20:19 và kiểm bằng một phiên chỉ đọc (§5, bước 18–20) |

## 3. Từng thao tác UI và HTTP

Cột HTTP được suy từ trạng thái UI Android và **đối chiếu với log Backend** (`logs/backend-dev.log`, theo `requestId`). Log Backend không ghi status code trực tiếp; mỗi dòng nêu bằng chứng cụ thể.

| # | Giờ (ICT) | Thao tác UI | HTTP | Bằng chứng (UI / log Backend) |
|---|---|---|---|---|
| 1 | 20:00:56 | Mở app → màn Đăng nhập | — | Chú thích Demo PIN/PUK **ẩn** (E2E-02 vẫn đúng) |
| 2 | 20:01:50 | Đăng nhập ADMIN | `GET /auth/me` **200** | Vào Dashboard "Chào buổi tối, cô dev.admin" |
| 3 | 20:02:11 | Mở Đầu đọc | `GET /virtual-readers` **200** | Liệt kê `JAVACOS Virtual Contact Reader 0 · Có thẻ`, `Contactless Reader 1 · Không có thẻ` |
| 4 | 20:02:19 | Chọn Reader 0 → **Cắm thẻ · mở phiên** | `POST /card-sessions` **201** | UI: CONNECTED, ACTIVE. Log `51ae90bf`: handle T=1, "Card session `d1c4680e…` opened on 'JAVACOS Virtual Contact Reader 0' by dev.admin"; SELECT 9000; GET_STATUS 11 B 9000 |
| 5 | 20:02:50 | Xem trạng thái | — | CardUID **`F102030405060708`**, PIN 3, PUK 5, "Thẻ trong hệ thống: **Chưa đăng ký trong MySQL**", Sinh viên "—", Phiên `d1c4680e…` |
| 6 | 20:02:58–20:03:13 | Quét toàn màn hình trước PIN | — | **Không** có MSSV/họ tên/ngày sinh/lớp/hạn thẻ, số dư, nợ, tiền phạt, sách mượn. Khối bảo vệ chỉ ghi "Hồ sơ, sách đang mượn, số dư và nợ trên thẻ chỉ đọc sau VERIFY_PIN." cùng PinPad "Sinh viên tự nhập PIN (4–6 chữ số)" |
| 7 | 20:04:06–20:04:15 | Nhập PIN fixture trên PinPad | — | Chỉ hiện chấm tròn; không có chữ số trên màn hình hay trong UI dump |
| 8 | 20:04:15 | **Xác thực PIN** (bấm 1 lần) | `POST …/verify-pin` **200** | Log `bad05977` (20:04:17): GET_STATUS 9000 → **VERIFY_PIN INS 20 Lc 4 `sensitive` → SW 9000** → GET_STATUS 9000; "PIN verified on card F102030405060708" |
| 9 | 20:04:18 | (tự động) Đọc hồ sơ | `GET …/profile` **200** | Log `4e591f7d` (20:04:18): GET_STATUS 9000 → **GET_INFO INS 30 Le 100 → 100 B + 9000** |
| 10 | 20:05:16 | Hồ sơ hiển thị (§5) | — | Khối "JAVA CARD · GET_INFO (sau VERIFY_PIN)". `screencap` = **0 byte** vì FLAG_SECURE (§6) |
| 11 | 20:05:54 | **Đọc lại trạng thái** (+96 s sau GET_INFO, cùng phiên) | `GET …/status` **200** | Log `2571ca9d` (20:05:56): GET_STATUS 9000. UI: hồ sơ vẫn hiển thị, "Đọc lúc" của trạng thái 20:05; **không** VERIFY lại |
| 12 | 20:06:52 | **Rút thẻ · đóng phiên** | `DELETE /card-sessions/{id}` **204** | Log `2702dbfb` (20:06:53): "Card session d1c4680e… closed (closed by client)". UI: NO CARD, "Đã rút thẻ · phiên đã đóng. Backend đã reset thẻ và giải phóng đầu đọc." |
| 13 | 20:07:15–20:07:41 | Quét sau Eject | — | **Không còn** dữ liệu bảo vệ trên mọi trang |
| 14 | 20:07:58 | Cắm thẻ lại (kiểm reader đã giải phóng) | `POST /card-sessions` **201** | Log `f4e157d4` (20:08:06): handle mở lại ngay; phiên `f1db89a7…` opened; SELECT 9000, GET_STATUS 9000. UI: CONNECTED ACTIVE, PIN **3**, **không** có hồ sơ (phiên PIN cũ không mang sang) |
| 15 | 20:09:07 | Eject lần 2 | — | **Script** không tìm thấy nút (lỗi định vị của script, không phải của app), nên không gửi gì |
| 16 | 20:10:03 | Eject lần 2 (thử lại sau khi cuộn đúng) | `DELETE` **204** | Log 20:10:04: "`f1db89a7…` closed (closed by client)", trong hạn idle 2 phút |
| 17 | ~20:19 | Cài APK đã sửa BUG-1, đăng nhập lại | 200 | — |
| 18 | 20:19:07 | Cắm thẻ (chỉ đọc) | `POST` **201** | Log 20:19:21: `a44210c4…` opened |
| 19 | 20:19:51 | Xem dòng idle | — | "Tự đóng khi không dùng: **2 phút sau lần dùng cuối**" (đã sửa) |
| 20 | 20:20:14 | Eject | `DELETE` **204** | Log 20:20:15: `a44210c4…` closed (closed by client) |

## 4. VERIFY_PIN

- **Kết quả:** **PASS**. Một lần bấm → một request `verify-pin` → một APDU VERIFY (INS 20) → SW 9000 → HTTP 200.
- **Sau VERIFY:** `pinTriesLeft` vẫn là **3** (UI và GET_STATUS ở bước 11 và 14).
- **Không retry:** cả phiên `d1c4680e` chỉ có **một** INS 20.
- **Không SELECT lại:** chỉ có một INS A4, lúc mở phiên.

## 5. GET_INFO

**PASS.** Dữ liệu thật đọc từ chip qua REST, hiển thị trên Emulator. Đây là dữ liệu giả của fixture, đã công khai trong bàn giao Applet và báo cáo M2B.1.

| Trường UI | Giá trị trên Emulator | M2B.1 (REST trực tiếp) |
|---|---|---|
| MSSV trên thẻ | `PCSC-TEST-01` | `PCSC-TEST-01` ✅ |
| Họ và tên | `Sinh viên thử` | ✅ (UTF-8 hiển thị đúng dấu) |
| Ngày sinh | `03/12/2004` | `2004-12-03` ✅ |
| Lớp / Khoa | `PCSC QA` | ✅ |
| Hạn thẻ | `31/12/2030` | `2030-12-31` ✅ |
| Đọc lúc | `03/12/2026 20:04` | `readAt` từ Backend |

- **Nguồn dữ liệu:** REST thật, không phải DemoRepository. Có request `4e591f7d` với GET_INFO 100 B trên Backend; build Remote (`REMOTE_CARD_PIN=true`); dữ liệu khớp fixture trên chip.
- **Chờ 30–60 giây và đọc lại hồ sơ (task 2 bước 12):** UI **chưa có** nút đọc lại hồ sơ khi đã mở khoá; `CardPinGate.loadProfile` chỉ chạy ở pha VERIFIED. Đã làm phần UI hỗ trợ: sau +96 s, "Đọc lại trạng thái" trong cùng phiên thành công (GET_STATUS 9000), phiên vẫn sống, hồ sơ vẫn hiển thị, không VERIFY lại. Việc GET_INFO lần hai sau +54 s đã được Backend kiểm ở M2B.1. Ghi backlog BL-2.

## 6. Bảo vệ dữ liệu trước PIN

| Kiểm tra | Kết quả |
|---|---|
| Trước VERIFY_PIN: hồ sơ bảo vệ, số sách mượn, số dư, tiền phạt | **Không hiển thị** (quét UI dump mọi trang, bước 6) |
| Không gọi GET_INFO trước PIN | **Đúng.** Từ lúc mở phiên (20:02:28) tới VERIFY (20:04:17), log Backend không có INS 30 hay request profile nào |
| Tên/MSSV trước PIN | Không hiển thị. Thẻ test **chưa có bản ghi `cards` trong MySQL** (UI: "Chưa đăng ký trong MySQL", Sinh viên "—"). Ghi **backlog BL-1**; không tạo bản ghi giả, không coi là lỗi của VERIFY/GET_INFO |
| PIN không lưu, không hiển thị lại | PinPad chỉ hiện chấm; sau VERIFY bàn phím biến mất. PIN không xuất hiện trong UI dump. Code: `char[]` bị xoá, `PinBody` one-shot và bị xoá (test từ trước) |
| FLAG_SECURE khi hồ sơ hiển thị | **Bật.** `screencap` trả 0 byte lúc hồ sơ hiện (bước 10); sau Eject chụp được bình thường (199 KB). Không tắt bảo vệ để chụp ảnh. Bằng chứng nội dung lấy từ UI dump (cây accessibility) |
| Sau Eject | Hồ sơ **biến mất** trên mọi trang (bước 13) |
| Phiên mới sau Eject | Không mang hồ sơ hay trạng thái PIN cũ sang (bước 14) |
| Crash | **Không** có crash app trong cả lượt |

## 7. Eject và giải phóng reader

- **Eject:** DELETE xử lý ngay; Backend ghi "closed (closed by client)" cho cả 3 phiên Android: `d1c4680e`, `f1db89a7`, `a44210c4`.
- **Reader được giải phóng:** sau Eject lần 1, một phiên mới mở được ngay (bước 14).
- **Cân bằng phiên:** log Backend từ lúc khởi động có **5 opened / 5 closed** (2 của Backend M2B.1, 3 của Android). **Không còn phiên nào mở** khi kết thúc. Emulator đã tắt (`adb emu kill`).
- **Log Backend từ 20:02 tới hết lượt:**
  - `WARN`/`ERROR`: **0**;
  - `SCARD_*` / `CARD_COMMUNICATION_FAILED`: **0**;
  - `backend-dev.err.log`: 0 byte;
  - INS đã gửi: A4 ×2, 04 ×6, **20 ×1**, **30 ×1**. **Không có APDU ghi.**

## 8. Build / test

| Lệnh | Kết quả |
|---|---|
| `./gradlew assembleDebug` (APK dùng cho E2E, trước khi sửa) | EXIT 0 |
| `./gradlew assembleDebug testDebugUnitTest --rerun-tasks` (sau khi sửa BUG-1) | **EXIT 0 — 174/174 test pass** |
| `lintDebug` | Không chạy (RAM) |

## 9. Bug / blocker / backlog

| ID | Loại | Nội dung | Xử lý |
|---|---|---|---|
| BUG-1 | Android, nhỏ (đã sửa) | Dòng "Tự đóng khi không dùng: lúc HH:mm" lấy `idleExpiresAt` lúc mở phiên và không cập nhật, trong khi Backend gia hạn idle sau mỗi request (Eject sau hơn 4 phút vẫn 204). Hiển thị mốc giờ sai | `ReaderFragment`: luôn hiện "2 phút sau lần dùng cuối". Đã kiểm trên Emulator (bước 19) |
| ENV-1 | Môi trường | Host thiếu RAM → SystemUI ANR một lần khi mở app | "Close app" → bình thường. Không ảnh hưởng kết quả |
| BL-1 | Backlog | Tên/MSSV trước PIN cần ánh xạ CardID → `cards` → `students` trong MySQL. Thẻ test chưa có bản ghi (không tạo giả) | Sau khi có ISSUE thật hoặc dữ liệu `cards` hợp lệ |
| BL-2 | Backlog (UI) | Chưa có nút "Đọc lại hồ sơ" khi đã UNLOCKED. GET_INFO lặp lại không cần VERIFY đã được Backend chứng minh ở M2B.1 | Tuỳ Project Lead; không bắt buộc cho M2 |
| B-1 | Blocker (ngoài phạm vi) | REST ISSUE_CARD / reconcile trên JCIDE chưa chạy. Cần thẻ BLANK độc lập; **không** được ISSUE lên `F102030405060708` | Project Lead / Applet |

## 10. Git

- `ReaderFragment.java` (BUG-1) cùng báo cáo này và `ANDROID_IMPLEMENTATION_STATUS.md` được commit local trên `feature/m2a-android-card-issuance-prep`, **không push**.
- Code (BUG-1): `64dca27`. Tài liệu (báo cáo này + STATUS): commit kế tiếp.
- Không commit credentials, PIN hay ảnh chụp. Ảnh và UI dump chỉ nằm trong scratchpad của phiên, ngoài repo.

## 11. Kết luận

| Hạng mục | Trạng thái |
|---|---|
| **M2B.2 Android Real E2E VERIFY_PIN / GET_INFO** | **PASS** (Emulator + Backend `6ca55a2` PID 221996 + PC/SC + JCIDE) |
| VERIFY_PIN (B04) | **REAL BACKEND INTEGRATED — E2E VERIFIED** |
| GET_INFO / hồ sơ bảo vệ (C02 Remote) | **REAL BACKEND INTEGRATED — E2E VERIFIED** |
| ISSUE_CARD / reconcile | IMPLEMENTED — UNVERIFIED REAL BACKEND (chưa chạy, không thuộc lượt này) |
| M2 E2E tổng thể | **Chưa PASS** (thiếu ISSUE thật) |
