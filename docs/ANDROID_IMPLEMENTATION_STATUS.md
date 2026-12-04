# ANDROID IMPLEMENTATION STATUS — SMART LIBRARY

> **Checklist tiến độ dài hạn.** Agent/developer **bắt buộc cập nhật file này sau mỗi lần code** (cột Status, Tested, Notes và nhật ký ở cuối).
> **Baseline:** 02/12/2026 · commit `b102336`. **Cập nhật M1 (03/12/2026):** nhánh `feature/m1-android-backend-integration` — commit `c1df9ea` (UI sync), `195c57d` (Phase 1), `8dc55e5` (docs) + Card Session (M1, xem [`handoffs/M1_ANDROID_RESULT.md`](handoffs/M1_ANDROID_RESULT.md)).
> **Bằng chứng chi tiết:** [`ANDROID_INITIAL_AUDIT.md`](ANDROID_INITIAL_AUDIT.md) · API: [`ANDROID_API_INVENTORY.md`](ANDROID_API_INVENTORY.md) · Luồng: [`ANDROID_SCREEN_FLOW_MAP.md`](ANDROID_SCREEN_FLOW_MAP.md)

## Chú giải

**Status**

| Status | Định nghĩa |
|---|---|
| `IMPLEMENTED & VERIFIED` | Có code thật, có bằng chứng chạy và đã test |
| `IMPLEMENTED — UNVERIFIED` | Có code xử lý thật (không mock) nhưng chưa kiểm chứng runtime đầy đủ |
| `IMPLEMENTED — UNVERIFIED REAL BACKEND` | Gọi REST thật theo hợp đồng Backend đã đối chiếu source, có Mock HTTP test (MockWebServer), **chưa** chạy với Backend thật |
| `REAL BACKEND INTEGRATED` | Đã chạy end-to-end với Spring Boot + MySQL thật, có bằng chứng (từ 03/12/2026: Auth, Sinh viên, Card Session mở/đóng — xem `handoffs/M1_ANDROID_REAL_E2E_RESULT.md`) |
| `UI ONLY` | Có màn hình, không có nghiệp vụ/networking |
| `MOCK` | UI + ViewModel + Repository hoàn chỉnh nhưng kết quả do `demo/MockBackend` (RAM) sinh ra |
| `PARTIAL` | Một phần luồng xong, phần khác thiếu |
| `PLANNED` | Có trong tài liệu, chưa code |
| `NOT FOUND` | Không có bằng chứng trong source |
| `BLOCKED` | Phụ thuộc Backend/Applet/quyết định chưa có |

**Cột UI / Logic / API / Tested:** `[x]` = có bằng chứng · `[~]` = một phần / chỉ mock · `[ ]` = chưa có.
- *Logic* = logic nghiệp vụ phía app (ViewModel + repository mock). Đánh `[~]` vì logic thật thuộc Backend/Applet.
- *API* = gọi REST thật. Từ Phase 1 (03/12/2026): **Auth + Sinh viên** gọi REST thật khi `smartlib.remoteAuth/remoteStudents=true` (mặc định debug). Từ M1: **Đầu đọc ảo (Card Session, GET_STATUS)** khi `smartlib.remoteCardSession=true` (mặc định). Các module khác vẫn mock (`USE_MOCK=true`).
- *Tested* = có test tự động hoặc bằng chứng chạy được ghi lại. `[~]` ở Auth/Sinh viên = Mock HTTP test (MockWebServer), chưa phải Backend thật. Từ 03/12/2026 có bằng chứng Emulator + Backend thật (thao tác adb, chưa có test instrumented) cho Auth/Sinh viên/Card Session.

**Priority:** P0 = bắt buộc cho luồng demo chính end-to-end · P1 = bắt buộc để hoàn chỉnh đồ án · P2 = mở rộng.

> ✅ **03/12/2026:** Auth, Hồ sơ sinh viên, Quản lý sinh viên (ADMIN) và Card Session (virtual-readers/POST/DELETE) đạt `REAL BACKEND INTEGRATED` trên Emulator. Retest 15:57 sau Backend P0 fix `ab5b207`: "Đọc lại trạng thái" PASS 3/3 (E2E-01 đã sửa) → **M1 Android PASS** (`handoffs/M1_ANDROID_FINAL_RETEST.md`). Các module khác vẫn MOCK. Toàn bộ phụ thuộc Backend (chưa kết nối) và Applet (8/17 INS chưa có handler).

---

## 1. Tổng quan nhanh

| Nhóm | Số mục | MOCK | PARTIAL | UI ONLY | IMPL‑UNVERIFIED (gồm …REAL BACKEND) | NOT FOUND |
|---|---:|---:|---:|---:|---:|---:|
| Student (U01–U10 + phụ) | 13 | 8 | 0 | 2 | 2 | 1 |
| Admin A (tài khoản/độc giả) | 4 | 0 | 0 | 0 | 3 | 1 |
| Admin B (Smart Card) | 8 | 6 | 0 | 0 | 2 | 0 |
| Admin C (hồ sơ/ảnh) | 5 | 3 | 1 | 0 | 0 | 1 |
| Admin D (sách) | 5 | 5 | 0 | 0 | 0 | 0 |
| Admin E (E01–E02) | 2 | 2 | 0 | 0 | 0 | 0 |
| Admin F (ví) | 5 | 5 | 0 | 0 | 0 | 0 |
| Admin G (nhật ký/đối soát) | 5 | 4 | 1 | 0 | 0 | 0 |
| Hạ tầng (S01–S08) | 8 | 1 | 2 | 0 | 5 | 0 |

---

## 2. STUDENT

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| U01 | Login / Logout | `ui/auth/LoginFragment`, `ui/common/ProfileFragment` (logout) | [x] | [x] | [x] | [x] | **REAL BACKEND INTEGRATED** (E2E 03/12) | P0 | Phase 1: `RemoteAuthRepository` → `GET /api/v1/auth/me` (HTTP Basic); vai trò từ Backend (`STUDENT`→`Role.USER`); bỏ chọn vai trò & điền sẵn ở chế độ Remote; lỗi 401 INVALID_CREDENTIALS/ACCOUNT_LOCKED/ACCOUNT_DISABLED, mạng. Logout xóa `CredentialStore` + `SessionManager`. Tested = MockWebServer (12 test); **chưa chạy với Backend thật** (Backend không chạy khi kiểm tra) · M2C 04/12: đăng nhập Emulator bằng tài khoản STUDENT vừa cấp từ app (m2acc01) → màn STUDENT |
| U02 | Home Dashboard | `ui/student/dashboard/StudentHomeFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Thẻ thu nhỏ, banner hạn trả/quá hạn, sách đang mượn, gợi ý sách |
| U03 | Student Profile | `ui/common/ProfileFragment` (studentProfile) | [x] | [x] | [x] | [x] | **REAL BACKEND INTEGRATED** (E2E 03/12) | P0 | `GET /api/v1/students/me` (Backend xác định theo tài khoản, không dùng id client). Hiển thị MSSV, họ tên, ngày sinh, lớp/khoa. Họ tên dùng làm `displayName` sau login. Tested = MockWebServer |
| U04 | Digital Library Card | `ui/student/card/MyCardFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Có nhãn "đồng bộ Backend/MySQL"; chưa hiển thị `lastSyncedAt` |
| U05 | Book Search & Detail | `ui/student/catalog/ExploreFragment`, `BookDetailFragment` | [x] | [~] | [~] | [ ] | MOCK (Remote sẵn) | P1 | `RemoteBookRepository` có nhưng path cũ `api/books`, cờ mock đang bật |
| U06 | Current Loans | `ui/student/loans/MyLoansFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Nhãn quá hạn/sắp hạn |
| U07 | Loan Details & History | `ui/common/LoanDetailFragment`, `ui/student/loans/LoanHistoryFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Phạt tạm tính/đã chốt, mã giao dịch |
| U08 | Wallet & Fines | `ui/student/card/WalletFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Số dư/nợ lấy từ `SmartCard` mock; cần `/students/me/wallet` + `lastSyncedAt` |
| U09 | Transaction History & Receipt | `WalletFragment` → `ui/common/TxDetailFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Trước/sau số dư, nợ, counter |
| U10 | Change Card PIN (SV) | — | [ ] | [ ] | [ ] | [ ] | **NOT FOUND** | P1 | Chỉ có `ChangePinFragment` dành cho ADMIN. Cần quyết định: SV đổi PIN bằng cách nào khi thẻ ở quầy (card-session của SV?) → **BLOCKED** bởi OD card-session · M3-PIN: đổi PIN thẻ có ở ADMIN tại quầy (B09); STUDENT tự đổi vẫn chờ ownership contract |
| U‑x1 | Cảnh báo quá hạn / sắp hạn | StudentHome, MyLoans, LoanDetail | [x] | [~] | [ ] | [ ] | MOCK | P1 | |
| U‑x2 | Thông báo / tùy chọn nhắc hạn | ProfileFragment (công tắc) | [~] | [ ] | [ ] | [ ] | UI ONLY | P2 | `static PREFS` trong RAM, không có tác dụng; không có màn Thông báo cho SV, không push |
| U‑x3 | Danh sách muốn đọc | BookDetailFragment | [x] | [ ] | [ ] | [ ] | UI ONLY | P2 | `static Set WISH` trong RAM |

## 3. ADMIN

### A. Account & Student Management

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| A01 | Admin Login | LoginFragment, AdminMoreFragment (logout) | [x] | [x] | [x] | [x] | **REAL BACKEND INTEGRATED** (E2E 03/12) | P0 | Như U01; Hồ sơ thủ thư (Remote) hiện tên đăng nhập/vai trò/trạng thái thật |
| A02 | Quản lý độc giả (thêm/sửa/tìm) | `ui/admin/reader/PatronListFragment`, `PatronFormFragment` | [x] | [x] | [x] | [x] | **REAL BACKEND INTEGRATED** (E2E 03/12) | P0 | `GET /api/v1/students` (keyword, hasAccount, page, size; phân trang Backend, tải thêm khi cuộn, debounce 350ms), `POST` (201/400 fieldErrors/409), `PATCH` chỉ trường đã đổi; MSSV khóa khi sửa. Không có xóa (Backend không có). Lọc classDepartment/sort có trong API client nhưng chưa có UI. **E2E 04/12 (M2C):** Emulator + Backend DEV: Thêm M2ACC01 → `POST /students` 201 (id 6, createdAt khớp giây bấm Lưu); danh sách tải lại từ Backend ("5 / 5" = `page.totalElements`); force-stop + đăng nhập lại vẫn còn |
| A03 | Chi tiết độc giả | `PatronDetailFragment` | [x] | [x] | [~] | [x] | **REAL BACKEND INTEGRATED** (hồ sơ, E2E 03/12) · Thẻ/Mượn: chưa tích hợp | P0 | `GET /api/v1/students/{id}` (404 hiển thị lỗi). Ở chế độ Remote phần Thẻ/Mượn hiện ghi chú "chưa tích hợp" thay vì dữ liệu mock · M2C: trạng thái tài khoản (Đã có / Chưa có) + nút "Cấp tài khoản" khi `userId` null; quay lại → GET hồ sơ mới |
| A04 | Quản lý trạng thái tài khoản Android | — | [ ] | [ ] | [ ] | [ ] | **NOT FOUND** | P1 | Không có màn users/status; cần `/users`, `PATCH /users/{id}/status` |
| A05 | Cấp tài khoản STUDENT cho hồ sơ | `ui/admin/reader/StudentAccountFragment`, `viewmodel/StudentAccountFlow` + `StudentAccountViewModel`, `repository/remote/RemoteUserAccountRepository`, `network/dto/StudentAccountBody` | [x] | [x] | [x] | [x] | **REAL BACKEND INTEGRATED — E2E VERIFIED (M2C, 04/12)** | P0 | `POST /api/v1/users` (ADMIN), cờ `smartlib.remoteUsers`. Role cố định STUDENT trong body (không tạo ADMIN được, kể cả chèn JSON qua mật khẩu); `studentId` = hồ sơ đang xem. Mật khẩu `char[]` → body byte (one-shot, xoá sau gửi), ô nhập `setSaveEnabled(false)`, không autofill, FLAG_SECURE, xoá ô sau gửi; không lưu/log. Kiểm phía client theo `CreateUserRequest` (username 3–80 ký tự `[A-Za-z0-9._-]`, mật khẩu 8 ký tự–72 byte UTF-8, nhập lại khớp). Lỗi: 409 `USERNAME_ALREADY_EXISTS` → ô tên; 409 `STUDENT_ALREADY_LINKED` → "đã có tài khoản"; 400 fieldErrors; mạng/5xx → chỉ đọc lại `GET /students/{id}` (không tự POST lại; `userId` ≠ null → đã liên kết). Tested: unit 12 (`StudentAccountFlowTest`) + 4 (`StudentAccountBodyTest`) + MockWebServer 10 (`RemoteUserAccountRepositoryTest`). **E2E 04/12:** cấp `m2acc01` cho M2ACC01 → 201 (user 5, ACTIVE), hồ sơ 6 `userId`=5; 409 trùng username trên Backend thật; đăng xuất ADMIN → đăng nhập STUDENT → `auth/me` STUDENT/studentId 6, `students/me` đúng hồ sơ. Xem `docs/handoffs/M2_ANDROID_STUDENT_ACCOUNT_MANAGEMENT_RESULT.md` |

### B. Smart Card Management

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| B01 | Chọn Virtual Reader, Insert/Eject (Card Session) | `ui/admin/card/ReaderFragment` (`readerPicker`, `remotePanel`), `viewmodel/ReaderDeviceViewModel` (`loadReaders/openSession/eject/reset`), `viewmodel/CardSessionLifecycle`, `repository/remote/RemoteCardSessionRepository` | [x] | [x] | [x] | [x] | **REAL BACKEND INTEGRATED** | P0 | E2E 03/12 (retest 15:54–15:59, Backend `ab5b207`): POST 201 BLANK/PIN 3/PUK 5; GET status ×3 trong một phiên (nghỉ 34/59/91 s) 200; DELETE 204; Insert lại 201; reader giải phóng, không leak. E2E-01 đã sửa phía Backend. M1: `GET /virtual-readers`, Insert = `POST /card-sessions {readerName}` (lưu `sessionId`), Eject = `DELETE` (204). Một phiên/một request tại một thời điểm; rút thẻ khi POST đang chạy → DELETE phiên trả về muộn; đăng xuất → DELETE trước khi xóa credentials; huỷ Activity → DELETE best-effort; 401 toàn cục → bỏ phiên cục bộ. Lỗi BUSY/NOT_PRESENT/READER_NOT_FOUND/UNAVAILABLE/SESSION_NOT_FOUND/MISMATCH/5xx/mạng có thông điệp riêng. Tested: MockWebServer 17 + lifecycle 17. **Chưa chạy Backend thật/emulator** (Backend không khởi động được: MySQL từ chối đăng nhập). Demo Mode giữ đầu đọc mock (`CardPicker`) |
| B02 | Phát hành thẻ (ISSUE_CARD) + đối soát UNKNOWN | Remote: `RemoteIssueCardFragment` (6 bước) + `IssueFlow`/`IssueRegistry` + `RemoteCardIssueRepository` · Demo: `IssueCardFragment` | [x] | [x] | [x] | [x] | MOCK (Demo) · Remote **REAL BACKEND INTEGRATED — E2E VERIFIED (M2B.4, đường thành công)** | P0 | REST M2 v1.0 APPROVED §1–2, §5 (Backend `6ca55a2`): `POST /cards/issue`, `POST /cards/operations/{id}/reconcile`; cờ `smartlib.remoteCardIssue`. PUK 8 số SecureRandom hiển thị cho thủ thư TRƯỚC khi gửi, phải xác nhận đã lưu; key UUID một lần/lần phát hành; không gửi đồng thời; mạng/5xx → "Gửi lại yêu cầu cũ" cùng key+body; `CARD_OPERATION_UNKNOWN` → khoá + đối soát; reconcile `CARD_MISMATCH` → vẫn UNKNOWN; app bị đóng → dấu vết không bí mật chặn ISSUE mới. Tested: MockWebServer 19 (`RemoteCardIssueRepositoryTest`) + unit 21 (`IssueFlowTest`) + 17 (`IssueCardDraftTest`). **Chưa** chạy Backend thật/JCIDE/Emulator. Xem `docs/handoffs/M2_ANDROID_ISSUE_RECONCILE_RESULT.md` **M2B.4 (03/12 21:36):** Emulator + Backend `6ca55a2` + JCIDE: ISSUE một lần cho M2DEMO01 → SUCCEEDED/`9000`, CardID `63919D6BCCF77C08`, MySQL ISSUED/ACTIVE/current. Đã sửa BUG-2 (vòng lặp GET_STATUS ở màn thành công; chưa kiểm lại trên Emulator). Reconcile UNKNOWN/replay **chưa** kiểm thật. Xem `docs/handoffs/M2_ANDROID_ISSUE_CARD_REAL_E2E_RESULT.md` **M2B.5:** bước Xác nhận kiểm phiên bằng `GET /card-sessions/{id}/status` (`IssueSessionGate`): chỉ phát hành khi đúng phiên + đúng đầu đọc + BLANK + kết quả kiểm < 60 s; 404/5xx → "Mở phiên mới" (gắn phiên mới cho flow READY chưa gửi, giữ key + PUK; không tự ISSUE). BUG-2: `AfterIssueRefresh` (một GET_STATUS mỗi flow). Unit + MockWebServer; chưa E2E ISSUE thật cho đường mới. |
| B03 | Đọc trạng thái thẻ (GET_STATUS) | `ReaderFragment.remoteStatus()` (Remote) · `status()` (Demo) | [x] | [x] | [x] | [~] | **IMPLEMENTED — UNVERIFIED REAL BACKEND** | P0 | Remote: `ChipStatusResponse` → CardUID, Applet State (BLANK/ACTIVE/PIN_BLOCKED/DESTROYED), PIN tries, PUK tries + cardId/studentId MySQL, readAt, idleExpiresAt. "Đọc lại trạng thái" = `GET /card-sessions/{id}/status` do người dùng bấm (không polling). Không hiển thị dữ liệu bảo vệ; không có nút PIN (VERIFY_PIN chưa có trên Backend). Demo vẫn dùng `SmartCard` mock (CC-07 chỉ còn ở Demo) |
| B04 | VERIFY_PIN + GET_INFO (hồ sơ bảo vệ) | Remote: `ReaderFragment` khối dữ liệu bảo vệ + `CardPinGate` + `RemoteCardPinRepository` · Demo: `PinSheet`, `PinPadView` | [x] | [x] | [x] | [x] | MOCK (Demo) · Remote **REAL BACKEND INTEGRATED — E2E VERIFIED (M2B.2, 03/12)** | P0 | M2 v1.0 APPROVED §3–4 (đối chiếu `6ca55a2`; không đổi so với DRAFT `9c5f591`): `POST /card-sessions/{id}/verify-pin`, `GET /card-sessions/{id}/profile`; cờ `smartlib.remoteCardPin`. Tested: MockWebServer 20 (`RemoteCardPinRepositoryTest`) + unit 23 (`CardPinGateTest`) + 1 (`abandon`). `error.details.pinTriesLeft`; 422 không retry; 409 BLOCKED/NOT_ISSUED/DESTROYED; profile 409 NOT_VERIFIED → nhập lại; `birthDate` null; Eject xoá hồ sơ; `PinBody` one-shot. (trước M2B.2 chỉ MockWebServer). Xem `docs/handoffs/M2_ANDROID_VERIFY_PROFILE_REMOTE_RESULT.md` **M2B.2 (03/12 20:02–20:07):** Emulator + Backend `6ca55a2` PID 221996 + JCIDE: Insert 201 → VERIFY_PIN 200 (SW 9000, 1 lần) → GET_INFO 200 (100 B) → hồ sơ `PCSC-TEST-01` → Eject 204; không có dữ liệu bảo vệ trước PIN/sau Eject. Xem `docs/handoffs/M2_ANDROID_ACTIVE_CARD_REAL_E2E_RESULT.md` |
| B09 | Đổi PIN thẻ (CHANGE_PIN) — ADMIN tại quầy | Remote: `ui/admin/card/RemoteChangePinFragment` (từ Đầu đọc → "Đổi PIN thẻ"; `ChangePinFragment` chuyển hướng sang đây ở Remote) + `viewmodel/ChangePinFlow` + `ChangePinViewModel` + `RemoteCardPinRepository.changePin` · Demo: `ChangePinFragment` (mock) | [x] | [x] | [x] | [x] | MOCK (Demo) · Remote **IMPLEMENTED — MOCK TESTED** (chưa Backend thật, chưa JCIDE) | P0 | M3-PIN-B1 (Backend `993c3bf`): `POST /card-sessions/{id}/change-pin {oldPin,newPin}` → 200 `{changed,cardUid,cardId,appletState,pinTriesLeft,pinVerified,changedAt}`; cờ `smartlib.remoteCardPinChange`. Không gọi verify-pin trước. Chỉ mở khi phiên CONNECTED + thẻ ACTIVE + còn lượt + có CardID MySQL; bấm xác nhận → 1 GET status (đúng phiên/CardUID/CardID/ACTIVE, làm mới idle) → đúng 1 POST. Phiên hết hạn/đổi thẻ → không gửi ghi. `ChangePinBody` (char[] → byte, 4–6 số ASCII, one-shot, wipe). Không tự gửi lại (timeout/5xx/mạng/UNKNOWN). Lỗi: 400 → ô; 404 → cắm lại; 409 MISMATCH → dừng; NOT_REGISTERED/NOT_ACTIVE → thẻ không hợp lệ; PIN_BLOCKED → cần PUK; 422 → `pinTriesLeft`; 502 `CARD_PIN_CHANGE_UNKNOWN` → "Chưa thể xác định PIN đã đổi hay chưa". Thành công + `pinVerified` → `CardPinGate.adoptVerified` (đọc GET_INFO không nhập lại PIN). FLAG_SECURE, ô số dạng mật khẩu, không autofill/lưu trạng thái, xoá ô. Tested: unit 26 + 3 + 2, MockWebServer 9. **Backend DEV đang chạy (PID 36976, khởi động trước `993c3bf`) chưa có endpoint** (probe → 404 `RESOURCE_NOT_FOUND`). Xem `docs/handoffs/M3_ANDROID_CHANGE_PIN_RESULT.md` |
| B10 | SET_INFO — sửa hồ sơ trên chip | Remote: `RemoteCardProfileFragment` (Đầu đọc, sau VERIFY_PIN → "Sửa hồ sơ trên chip"; `CardEditFragment` mode profile chuyển hướng) + `ProfileWriteFlow` | [x] | [x] | [x] | [x] | Remote **IMPLEMENTED — MOCK TESTED** (chưa Backend thật: DEV đang chạy chưa có endpoint; chưa JCIDE) | P1 | `PATCH /card-sessions/{id}/profile` body đề xuất `{fullName,birthDate,classDepartment}` (APDU 31, 84B). Cần phiên PIN; MSSV/CardID/hạn thẻ không đổi. Kiểm byte UTF-8 NFC (48/32), ngày sinh hợp lệ, chặn ghi khi không đổi; 422 `CARD_PROFILE_NOT_ENCODABLE` → ô. Thành công → đọc lại GET_INFO. Điền sẵn từ chip (GET_INFO), phân biệt với MySQL. Cờ `smartlib.remoteCardProfile`. |
| B11 | SET_PHOTO / GET_PHOTO — ảnh trên chip | Remote: `RemoteCardPhotoFragment` (Đầu đọc, sau VERIFY_PIN → "Ảnh trên chip"; `CardEditFragment` mode photo chuyển hướng) + `PhotoWriteFlow` + `PhotoReadFlow` | [x] | [x] | [x] | [x] | Remote **IMPLEMENTED — MOCK TESTED** (chưa Backend thật: DEV đang chạy chưa có endpoint; chưa JCIDE) | P1 | `PUT /card-sessions/{id}/photo` body đề xuất `image/jpeg` thô (APDU 33, 13 khối × 240B); `GET .../photo` nhận `image/jpeg` hoặc JSON base64. `PhotoCompressor` nén ≤ 3072B; kiểm SOI/EOI. Ghi xong → đọc lại 1 lần, so khớp từng byte. `CARD_PHOTO_INCOMPLETE` → ghi lại chỉ khi người dùng bấm. Cờ `smartlib.remoteCardPhoto`. |
| B05 | UNBLOCK bằng PUK (đặt PIN mới) | Remote: `RemoteUnblockFragment` (Đầu đọc → "Mở khoá PIN bằng PUK" / "Quên PIN · đặt lại bằng PUK"; `PukFragment` chuyển hướng ở Remote) + `UnblockFlow` + `RemoteCardDataRepository.unblock` · Demo: `PukFragment` (mock) | [x] | [x] | [x] | [x] | MOCK (Demo) · Remote **IMPLEMENTED — MOCK TESTED** (chưa Backend thật: DEV đang chạy chưa có endpoint; chưa JCIDE) | P1 | `POST /card-sessions/{id}/unblock` body đề xuất `{puk,newPin}` (APDU 2C). Một lệnh (bỏ VERIFY_PUK giả lập). Không cần PIN cũ/phiên PIN. Kiểm phiên GET → 1 POST, one-shot, không retry. 422 `CARD_PUK_INCORRECT` → `details.pukTriesLeft`; 0 lượt → thẻ huỷ; `*_UNKNOWN`/mạng/5xx → UNKNOWN. Thành công → `CardPinGate.afterUnblock` (LOCKED, VERIFY bằng PIN mới) + GET_STATUS. Cờ `smartlib.remoteCardUnblock`. Tested: unit + MockWebServer (`CardWriteFlowsTest`, `CardDataMockHttpTest`). |
| B06 | RENEW_CARD bằng PUK | `RenewFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | PUK 8 số + hạn mới, không PIN. **BLOCKED** ở hệ thống: Applet chưa có INS 34; endpoint chưa chốt (CC-11). Chưa chạy emulator |
| B07 | Thu hồi thẻ | `CardDetailFragment` (dialog lý do) | [x] | [~] | [ ] | [ ] | MOCK | P1 | Không cần PIN/PUK (đúng spec: chỉ DB) |
| B08 | Xem lịch sử giao dịch thẻ | `CardDetailFragment` (lịch sử từ mock), `ReaderFragment.secured()` (số bản ghi) | [x] | [~] | [ ] | [ ] | MOCK | P1 | **BLOCKED**: Applet chưa có GET_HISTORY (INS 46) |

### C. Card Profile Management

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| C01 | Ghi hồ sơ lên thẻ khi phát hành | Remote: Backend lấy hồ sơ từ MySQL theo `studentId` (§6); Android kiểm trước MSSV ASCII ≤12, họ tên NFC ≤48 B, lớp/khoa NFC ≤32 B, DOB bắt buộc, không cắt (`IssueCardDraft`) · Demo: `IssueCardFragment` | [x] | [x] | [x] | [x] | MOCK (Demo) · Remote **REAL BACKEND INTEGRATED — E2E VERIFIED (M2B.4, đường thành công)** | P0 | 422 `CARD_PROFILE_NOT_ENCODABLE` hiển thị theo `fieldErrors`. Ảnh chip (≤3072 B) chưa thuộc M2 **M2B.4:** GET_INFO sau phát hành khớp MSSV/họ tên (UTF-8)/ngày sinh/lớp; hạn thẻ trên chip chưa đối chiếu bằng UI. |
| C02 | Đọc hồ sơ từ thẻ (sau PIN) | Remote: `ReaderFragment` khối GET_INFO + `CardPinGate` + `RemoteCardPinRepository` · Demo: `ReaderFragment.secured()`, `CardDetailFragment` | [x] | [x] | [x] | [x] | MOCK (Demo) · Remote **REAL BACKEND INTEGRATED — E2E VERIFIED (M2B.2)** | P0 | GET_INFO thật trên Emulator: MSSV/họ tên/ngày sinh/lớp/hạn từ chip; FLAG_SECURE; xoá khi Eject. Chưa có nút đọc lại hồ sơ khi UNLOCKED (backlog) |
| C03 | Cập nhật hồ sơ trên thẻ | `CardEditFragment` (mode profile) | [x] | [~] | [ ] | [ ] | MOCK | P1 | Trường name/faculty/cohort ≠ spec name/dob/class (CC-20); chưa validate byte UTF‑8 |
| C04 | Cập nhật ảnh thẻ | `CardEditFragment` (mode photo), `utils/PhotoCompressor`, `viewmodel/PhotoViewModel` | [x] | [x] | [ ] | [ ] | PARTIAL | P1 | Nén JPEG ≤ 3.072 B đo byte thật = **IMPLEMENTED — UNVERIFIED**; ghi thẻ = MOCK, chỉ gửi URI + size (CC-13) |
| C05 | Đọc ảnh từ thẻ | — | [ ] | [ ] | [ ] | [ ] | **NOT FOUND** | P1 | Ảnh hiện từ URI cục bộ; cần `GET /card-sessions/{id}/photo` |

### D. Book Management

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| D01 | Thêm sách | `BookFormFragment` | [x] | [~] | [~] | [ ] | MOCK (Remote sẵn) | P1 | `RemoteBookRepository.save` (path cũ) |
| D02 | Sửa sách | `BookFormFragment` | [x] | [~] | [~] | [ ] | MOCK (Remote sẵn) | P1 | PUT vs spec PATCH |
| D03 | Tra cứu sách | `BookListFragment`, `AdminBookDetailFragment` | [x] | [~] | [~] | [ ] | MOCK (Remote sẵn) | P1 | |
| D04 | Quản lý bản sao | `CopyListFragment` | [x] | [~] | [~] | [ ] | MOCK (Remote sẵn) | P1 | Không có thanh lý/xóa |
| D05 | Theo dõi tồn kho | `BookListFragment`/`AdminBookDetailFragment` (số bản sẵn), `CopyListFragment` (trạng thái) | [x] | [~] | [~] | [ ] | MOCK | P1 | Thiếu trạng thái `RESERVED` theo schema |

### E. Loan Management

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| E01 | Borrow Book | `ui/admin/loan/BorrowFragment` (6 bước) | [x] | [~] | [ ] | [~] | MOCK | P0 | Unit test `loanLimitAndOverdue`, `debtThreshold`. **BLOCKED**: Applet chưa có BORROW (INS 40); CC-09 |
| E02 | Return Book | `ReturnFragment` (7 bước) | [x] | [~] | [ ] | [~] | MOCK | P0 | Unit test `overdueRoundsUp`, `fineDeductsBalanceFirst`. **BLOCKED**: RETURN (INS 42) |
| E‑x | Lượt mượn đang hoạt động | `ActiveLoansFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | Nhắc trả = toast mô phỏng (UI ONLY) |

### F. Wallet & Fine Management

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| F01 | Top Up | `ui/admin/wallet/FinanceFragment` | [x] | [~] | [ ] | [~] | MOCK | P1 | Unit test `walletRules`. **BLOCKED**: TOPUP (INS 50) |
| F02 | Pay Fine | `FinanceFragment` | [x] | [~] | [ ] | [~] | MOCK | P1 | **BLOCKED**: PAY_FINE (INS 52) |
| F03 | Balance/Debt | CardDetail, Reader (sau PIN), FinOverview | [x] | [~] | [ ] | [ ] | MOCK | P1 | GET_BALANCE (INS 54) chưa có |
| F04 | Financial History | `TxListFragment`, `WalletFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | |
| F05 | Receipt Details | `TxDetailFragment`, biên lai cuối wizard (`WizardFragment.done`) | [x] | [~] | [ ] | [ ] | MOCK | P1 | Chưa hiển thị receipt 37B/counter theo `card_transactions` |

### G. Transaction & Reconciliation

| ID | Feature | Screen | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| G01 | Transaction Log | `TxListFragment`, `TxDetailFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | |
| G02 | Counter Reconciliation | `ReconListFragment`, `ReconDetailFragment` | [x] | [~] | [ ] | [ ] | MOCK | P1 | `COUNTER_MISMATCH` (spec: GAP/REPLAY) |
| G03 | Balance/Debt Reconciliation | — (chỉ có UNKNOWN_RESULT & counter) | [~] | [ ] | [ ] | [ ] | PARTIAL | P1 | Thiếu BALANCE/DEBT_MISMATCH |
| G04 | Reconciliation Alerts | AdminHome (cảnh báo), NotificationsFragment, ReconList | [x] | [~] | [ ] | [ ] | MOCK | P1 | |
| G05 | Revoked Cards | `CardListFragment` (chip "Thu hồi") | [x] | [~] | [ ] | [ ] | MOCK | P1 | Danh sách lọc, hiển thị lý do ở chi tiết |

## 4. Hạ tầng & chức năng hệ thống

| ID | Feature | Location | UI | Logic | API | Tested | Status | Priority | Notes |
|---|---|---|---|---|---|---|---|---|---|
| S01 | Role-based navigation & guard | `MainActivity`, `navigation/RoleGuard`, `nav_graph.xml` (`access`) | [x] | [x] | [x] | [ ] | IMPLEMENTED — UNVERIFIED | P0 | Role lấy từ `/auth/me` (Remote). 401 giữa phiên → `SessionManager.expire()` → về Login. Banner "CHẾ ĐỘ MÔ PHỎNG" trên màn còn dùng mock. Chưa kiểm tra trên emulator |
| S02 | HTTP Basic Auth client | `network/CredentialStore`, `network/BasicAuthInterceptor`, `network/ApiClient` | n/a | [x] | [x] | [x] | **IMPLEMENTED — UNVERIFIED REAL BACKEND** | P0 | Credentials chỉ trong RAM, chỉ lưu sau khi xác thực thành công; chỉ gửi tới đúng scheme+host+port Backend; không logging interceptor. Tested: `BasicAuthInterceptorTest` (4) + auth tests |
| S03 | Retrofit/API layer | `network/*`, `repository/remote/*` | n/a | [x] | [~] | [x] | PARTIAL | P0 | Envelope mới `{data,page,error}`; `RemoteCalls` parse error body + fieldErrors; Auth + Student Remote; Book Remote còn path cũ (Backend chưa có); 5 module khác chưa có Remote |
| S04 | Error/loading/empty states | `StateView`, `ListScreen`, `view_processing.xml`, `WizardFragment.busyOverlay` | [x] | [x] | [x] | [~] | IMPLEMENTED — UNVERIFIED | P0 | Lỗi HTTP 400/401/403/404/409/422/5xx + mạng → thông điệp tiếng Việt theo `error.code` (test MockWebServer); UI chưa kiểm tra emulator |
| S05 | Xử lý giao dịch UNKNOWN | `WizardFragment.done`, Recon*, `MockBackend.commit` | [x] | [~] | [ ] | [ ] | MOCK | P0 | Bật qua Settings; cần idempotencyKey (CC-19) |
| S06 | Card Session client (vòng đời phiên) | `viewmodel/CardSessionLifecycle`, `repository/CardSessionRepository`, cờ `smartlib.remoteCardSession` | n/a | [x] | [x] | [x] | **REAL BACKEND INTEGRATED** | P0 | Backend đã có 4 endpoint (đã chạy JCIDE thật theo tài liệu Backend). Android: unit test vòng đời 17 + MockWebServer 17. OD-01 (nhiều thẻ ảo) vẫn mở |
| S07 | Chế độ Demo (mock, reset, mạng nhanh, mất phản hồi) | `ui/common/SettingsFragment`, `demo/*` | [x] | [x] | n/a | [ ] | MOCK (công cụ) | P2 | Giữ lại sau cờ `USE_MOCK` |
| S08 | Unit/UI tests | `app/src/test/...` | n/a | n/a | n/a | [~] | PARTIAL | P1 | 73 unit test: LibraryRules 6, RemoteAuth 12, RemoteStudent 15, RemoteCardSession 17, CardSessionLifecycle 17, BasicAuthInterceptor 4, Fmt 2. Chưa có UI/instrumented/Backend thật |

---

## 5. Chi tiết theo chức năng — việc tiếp theo, phụ thuộc, blocker

> Định dạng: **Đã làm** · **Tiếp theo** · **Backend dep** · **Applet dep** · **Blocker** · **Files**

- **U01/A01 Login** — Đã làm (Phase 1): `RemoteAuthRepository` + `CredentialStore` (RAM) + `BasicAuthInterceptor` (giới hạn origin), role từ Backend, bỏ chọn role ở Remote, xử lý 401/locked/disabled/mạng, 401 giữa phiên → về Login. Tiếp theo: chạy thử với Backend thật + tài khoản test; quyết định có cần "ghi nhớ đăng nhập" (Keystore) hay không. Files: `ui/auth/LoginFragment`, `repository/remote/RemoteAuthRepository`, `network/*`, `utils/SessionManager`.
- **U03/A02/A03 Student** — Đã làm (Phase 1): `RemoteStudentRepository` (search phân trang, get, me, create, PATCH), form theo hợp đồng Backend + fieldErrors. Tiếp theo: kiểm thử Backend thật; UI lọc classDepartment/sort; xóa giá trị trường qua PATCH (cần Backend xác nhận); A04 (`/users`). Files: `ui/admin/reader/*`, `ui/common/ProfileFragment`, `model/Reader`, `viewmodel/PatronViewModel`.
- **U04/U06–U09 Student views** — Đã làm: UI + mock. Tiếp theo: endpoint `/me/*`, hiển thị `lastSyncedAt`. Backend: loans/wallet/transactions. Files: `ui/student/*`, `ui/common/*`, `viewmodel/StudentViewModel`.
- **U10 Đổi PIN SV** — Chưa có. Tiếp theo: chờ quyết định luồng (SV đứng tại quầy dùng card-session của admin, hay SV tự tạo session). Applet: CHANGE_PIN có handler. Blocker: OD card-session/ownership.
- **A04 Trạng thái tài khoản** — Chưa có. Tiếp theo: màn danh sách users + khóa/mở. Backend: `/users`.
- **B01/B03 Reader** — Đã làm (M1): Card Session REST (virtual-readers, POST/GET status/DELETE), `sessionId`, `ChipStatusResponse`, lỗi 404/409/503/504/502/mạng, vòng đời phiên. Demo giữ state machine mock. Tiếp theo: chạy với Backend thật + JCIDE trên emulator; dùng `cardId` khi mở phiên từ màn chi tiết thẻ; VERIFY_PIN/GET_INFO (chờ Backend). Applet: GET_STATUS (cần sửa destroyed C-02). Blocker: Backend chưa chạy được trên máy dev (thiếu DB credentials); OD-01. Files: `ui/admin/card/ReaderFragment`, `viewmodel/ReaderDeviceViewModel`, `res/layout/fragment_reader.xml`, `res/xml/scene_reader.xml`.
- **B02/C01 Issue** — Đã làm: wizard 6 bước mock. Tiếp theo: DTO spec, idempotencyKey, ảnh qua `PhotoCompressor`, chốt nguồn PUK/CardID. Backend: `/cards/issue`. Applet: ISSUE_CARD (có). Blocker: OD-07. Files: `ui/admin/card/IssueCardFragment`.
- **B04 VERIFY_PIN / GET_INFO** — Đã làm (M2A REST): Remote theo M2 DRAFT, MockWebServer + unit. Tiếp theo: kiểm Backend thật với thẻ ACTIVE (chưa có; thẻ BLANK → 409 CARD_NOT_ISSUED); không thử sai PIN trên thẻ thật khi chưa có UNBLOCK. Files: `repository/remote/RemoteCardPinRepository`, `network/dto/PinBody|VerifyPinResponse|CardProfileResponse`, `viewmodel/CardPinGate`, `ui/admin/card/ReaderFragment`.
- **B05 Unblock** — Tiếp theo: gộp 1 bước (CC-12). Applet: UNBLOCK (có). Files: `PukFragment`.
- **B06 Renew** — Tiếp theo: chốt endpoint (CC-11), gửi expiry dạng `YYYY-MM-DD`. Applet: RENEW_CARD **chưa có** → BLOCKED cho tích hợp. Files: `RenewFragment`.
- **B07/G05 Revoke** — Tiếp theo: `POST /cards/{id}/revoke`. Applet: không.
- **B08 History** — Applet GET_HISTORY chưa có → BLOCKED.
- **C02/C03 Profile** — Tiếp theo: endpoint profile, field theo spec, validate byte UTF‑8 (48/32). Applet: GET_INFO/SET_INFO (có).
- **C04/C05 Photo** — Đã làm: nén thật. Tiếp theo: upload bytes, đọc ảnh từ thẻ, xoay EXIF. Applet: GET/SET_PHOTO (có, cần test chunk C-06).
- **D01–D05 Books** — Tiếp theo: đổi path `/api/v1`, PATCH, `book-copies`, trạng thái `RESERVED/LOST/DAMAGED`. Backend: books/copies. Files: `ui/admin/book/*`, `repository/remote/RemoteBookRepository`.
- **E01/E02 Borrow/Return** — Tiếp theo: `/loans/precheck`, `/loans/borrow`, `/loans/{id}/return`, idempotencyKey, xử lý UNKNOWN không retry. Applet: BORROW/RETURN chưa có → BLOCKED. Files: `ui/admin/loan/*`, `viewmodel/LoanViewModel`.
- **F01–F05 Wallet** — Tiếp theo: `/wallet/topups`, `/wallet/fine-payments`, receipt DTO. Applet: TOPUP/PAY_FINE/GET_BALANCE chưa có → BLOCKED. Files: `ui/admin/wallet/*`, `viewmodel/WalletViewModel`.
- **G01–G04 Recon** — Tiếp theo: `/transactions`, `/reconciliation/issues`, enum `issue_type` theo schema. Files: `ui/admin/reconciliation/*`, `ui/admin/transaction/*`.

---

## 6. Nhật ký cập nhật

| Ngày | Người/Agent | Thay đổi | Build/Test |
|---|---|---|---|
| 02/12/2026 | Android Agent (onboarding) | Tạo checklist baseline từ audit; không sửa source | assemble + unit test: pass (UP-TO-DATE, 6/6); lint: không hoàn thành (thiếu RAM) |
| 03/12/2026 | Android Agent (Phase 1) | Tích hợp REST Auth (HTTP Basic `/auth/me`) + Student (`/students`, `/students/me`); envelope `{data,page,error}`; banner mô phỏng; 33 test MockWebServer. Xem `ANDROID_PHASE1_IMPLEMENTATION_REPORT.md` | compileDebug ✅, assembleDebug ✅ (remote & `-Psmartlib.remoteAuth=false`), testDebugUnitTest 39/39 ✅; lint không chạy; Backend thật: không chạy được (localhost:8080 không phản hồi); emulator: offline |
| 03/12/2026 | Android Agent (M1) | Tạo nhánh `feature/m1-android-backend-integration`, 3 commit bảo toàn code. Card Session REST: `RemoteCardSessionRepository`, `CardSessionLifecycle`, Reader Remote UI (chọn reader, Insert/Eject, GET_STATUS); cờ `smartlib.remoteCardSession`; banner ẩn ở `reader` khi Remote. Xem `handoffs/M1_ANDROID_RESULT.md` | assembleDebug ✅; `-Psmartlib.remoteAuth=false` compile ✅; testDebugUnitTest **73/73** ✅; Backend thật: **không khởi động được** (MySQL 1045 Access denied — thiếu `DB_PASSWORD`); emulator: offline, không chạy UI test; lint: không chạy |
| 03/12/2026 | Android Agent (M1 Real E2E) | E2E Emulator + Backend thật (PID 200144, PC/SC bật): login ADMIN/STUDENT, điều hướng role, `students/me`, list/search/filter/create/detail/PATCH/409; Card Session C1–C6. Phát hiện E2E-01 (GET_STATUS lần 2 CardException — Backend/JCIDE), E2E-02 (chú thích Demo PIN/PUK hiện ở Login Remote). Xem `handoffs/M1_ANDROID_REAL_E2E_RESULT.md` | Không đổi code; unit 73/73 (11:08); Real Backend: Auth/Students PASS, Card Session mở/đóng PASS, đọc lại FAIL; 409 BUSY NOT_RUN; lint không chạy |
| 03/12/2026 | Android Agent (M1 Final Retest) | Retest Card Reader trên Emulator với Backend `ab5b207` (PID 41540, P0 fix PC/SC exclusive): Insert → GET ×3 (0/+30/+60 s) → Eject → Insert → Eject. E2E-01 đã sửa. Không đổi code Android. Xem `handoffs/M1_ANDROID_FINAL_RETEST.md` | Real Backend + Emulator: **PASS** (201/200/200/200/204/201/204; 5 opened/5 closed; 404 cho phiên đã đóng); không APDU ghi; ANR SystemUI do host thiếu RAM (khắc phục bằng restart SystemUI); lint không chạy |
| 03/12/2026 | Android Agent (M2A) | Sửa E2E-02 (chú thích Demo PIN/PUK ở Login mặc định ẩn, chỉ hiện ở Demo) và E2E-03 (footer Demo ở Reader). Chuẩn bị M2: `RemoteIssueCardFragment`, `PukOnce`/`SecureScreen`/`OneTimeSecret`, `CardPinGate` + khối hồ sơ bảo vệ trong Reader, `IssueCardDraft`; interface `CardIssueRepository`/`CardPinRepository` chưa có bản Remote. Backend chưa có `REST_API_CONTRACT_M2_DRAFT.md` → không tạo DTO/Retrofit/MockWebServer M2. Xem `handoffs/M2_ANDROID_PREPARATION_RESULT.md` | assembleDebug ✅ (Remote + Demo compile ✅); testDebugUnitTest **96/96** ✅; Emulator: NOT_RUN (RAM 431 MB); Real Backend M2: NOT_RUN (chưa có API); lint không chạy |
| 03/12/2026 | Android Agent (M2A REST) | Tích hợp VERIFY_PIN + GET_INFO theo REST M2 DRAFT (Backend `9c5f591`, đọc READ-ONLY): DTO, `PinBody` (char[] → JSON, xoá sau gửi, one-shot), `RemoteCardPinRepository`, `error.details`/`pinTriesLeft`, cờ `smartlib.remoteCardPin`, `CardPinGate` (NOT_ISSUED/DESTROYED, không retry), `CardSessionLifecycle.abandon`. UI: PIN dành cho sinh viên; PUK thuộc quyền quản lý của thủ thư (chỉ đổi lời, không đổi luồng phát hành). `assembleDebug testDebugUnitTest --rerun-tasks` EXIT 0, 126/126; compile Demo + `remoteCardPin=false` OK. Không chạy Backend thật/JCIDE; `/cards/issue` chưa tích hợp (D2/D3/D5/D10 chưa duyệt). |
| 03/12/2026 | Android Agent (M2A Final) | Contract M2 v1.0 APPROVED (Backend `6ca55a2`): đối chiếu VERIFY_PIN/GET_INFO (không đổi); đồng bộ Master Spec v1.1 nguyên văn (`SMART_LIBRARY_MASTER_SPEC_v1_1.md`, sha256 `2dcc249f…`, v1.0 giữ lịch sử). ISSUE_CARD + reconcile: `IssueBody` (char[] → JSON, one-shot, xoá), `IssueCardResponse`, `ReconcileIssueRequest{sessionId}`, `RemoteCardIssueRepository`, `IssueFlow`/`IssueRegistry`/`PendingIssueStore` (idempotency, RETRY_SAME, UNKNOWN, UNVERIFIED), `IssueCardDraft` (DOB/NFC/byte/expiresOn ICT), wizard 6 bước có PUK của thủ thư; cờ `smartlib.remoteCardIssue`. `assembleDebug testDebugUnitTest --rerun-tasks` EXIT 0, **174/174**; Demo + tắt cờ compile OK. Không ISSUE thật, không JCIDE. |
| 03/12/2026 | Android Agent (M2B.2) | **Real E2E PASS** VERIFY_PIN/GET_INFO trên Emulator `Pixel_4_XL` + Backend `6ca55a2` (PID 221996) + PC/SC + JCIDE, thẻ ACTIVE `F102030405060708`: login ADMIN → Insert 201 → VERIFY_PIN 200 (PIN fixture, 1 lần, không lộ) → GET_INFO 200 → Đọc lại trạng thái +96 s → Eject 204; reader giải phóng (mở lại được); 3 phiên Android mở/đóng đủ. Sửa BUG-1 (dòng "Tự đóng khi không dùng" hiển thị mốc idle cũ). 174/174 test. Không ISSUE, không APDU ghi. |
| 03/12/2026 | Android Agent (M2B.4) | **Real E2E ISSUE_CARD PASS**: tạo M2DEMO01 (`POST /students` 201, id 4); wizard Android → `POST /cards/issue` một lần → INS 01 SW 9000, CardID `63919D6BCCF77C08`, MySQL card ISSUED/ACTIVE/current, operation SUCCEEDED `9000`. Sau đó Insert ACTIVE → VERIFY_PIN 200 → GET_INFO 200 (khớp hồ sơ) → Eject 204. Sửa BUG-2 (`RemoteIssueCardFragment` refresh lặp vô hạn sau thành công) và BUG-3 (banner mô phỏng trên wizard Remote). Backlog BL-3: idle 2 phút ngắn so với wizard. 174/174 test. M2 tổng thể chưa PASS (reconcile thật chưa kiểm). |
| 03/12/2026 | Android Agent (M2B.5) | **Ổn định Issue Wizard (không ISSUE thêm).** BL-3: `IssueSessionGate` + `CardSessionLifecycle.refresh(Done)` + `IssueFlow.rebindSession` (chỉ READY, chưa gửi); bước Xác nhận phân biệt Đang kiểm tra / Phiên hợp lệ · BLANK / Phiên hết hạn (Mở phiên mới) / Đang mở phiên / Đầu đọc bận / Sai đầu đọc / Thẻ không BLANK / Chưa kiểm được. BUG-2: `AfterIssueRefresh` + regression test (đối chứng mã cũ lặp >200 GET). Test mới: `IssueSessionGateTest` 13, `AfterIssueRefreshTest` 3, `IssueConfirmMockHttpTest` 6 → 196/196. Emulator chỉ đọc (thẻ ACTIVE): wizard bước 2 khoá Tiếp tục; không APDU ghi. Xem `docs/handoffs/M2_ANDROID_ISSUE_FLOW_STABILIZATION_RESULT.md`. |
| 04/12/2026 | Android Agent (M2C) | **Quản lý sinh viên & cấp tài khoản STUDENT.** Audit: tạo hồ sơ đã gọi `POST /api/v1/students` thật, danh sách tải lại từ Backend khi quay về (`observeData` → GET). Mới: `POST /api/v1/users` (`StudentAccountBody` role cố định STUDENT, one-shot, mật khẩu char[]), `RemoteUserAccountRepository`, `StudentAccountFlow` (EDITING/SENDING/REJECTED/CHECKING/UNCERTAIN/CREATED/LINKED; lỗi chưa xác định chỉ đọc lại hồ sơ), `StudentAccountFragment`, nút "Cấp tài khoản" ở chi tiết, cờ `smartlib.remoteUsers`. Test 222/222 (+26). E2E Emulator + Backend DEV (`2539fed`, chạy từ IntelliJ): M2ACC01 tạo (id 6) → còn sau khởi động lại app → 409 trùng username → cấp `m2acc01` (user 5) → đăng xuất → đăng nhập STUDENT → `auth/me`/`students/me` đúng. Không chạm thẻ/JCIDE/cards. Lint chưa chạy. |
| 04/12/2026 | Android Agent (M3-PIN-D1) | **CHANGE_PIN Remote (code + Mock test, chưa E2E).** `POST /card-sessions/{id}/change-pin` (Backend `993c3bf`): `ChangePinBody`, `ChangePinResponse`/`PinChange`, `CardPinChangeRepository` (+ `RemoteCardPinRepository`), cờ `smartlib.remoteCardPinChange`, `ChangePinFlow` (kiểm phiên GET trước khi ghi, đúng CardUID/CardID, không retry), `RemoteChangePinFragment` + nút "Đổi PIN thẻ" ở Đầu đọc, `ChangePinFragment` chuyển hướng ở Remote, `CardPinGate.adoptVerified`, thông điệp `CARD_NOT_REGISTERED/CARD_NOT_ACTIVE/CARD_PIN_CHANGE_UNKNOWN`. Test 262/262 (+40). Không gọi change-pin thật, không chạm thẻ/JCIDE. Blocker: Backend DEV chưa chạy bản `993c3bf`. Lint chưa chạy. |
| 04/12/2026 | Android Agent (M3 FINAL) | **UNBLOCK / SET_INFO / SET_PHOTO / GET_PHOTO Remote (code + Mock test, chưa Backend thật/E2E).** `CardWriteFlow` (khung chung: kiểm phiên GET trước khi ghi, đúng CardUID/CardID, không retry) + `UnblockFlow`/`ProfileWriteFlow`/`PhotoWriteFlow`/`PhotoReadFlow`, `OneShotBody`, `RemoteCardDataRepository`, `RemoteCalls.enqueueBytes`, 3 cờ mới, 3 màn Remote + nút ở Đầu đọc, chuyển hướng `PukFragment`/`CardEditFragment`. CHANGE_PIN giữ nguyên (chỉ sửa chữ "PUK chưa hỗ trợ"). Test 310/310 (+48). Probe Backend DEV: unblock 404, PATCH profile 405, photo 404 `RESOURCE_NOT_FOUND`. DTO là đề xuất — chờ `REST_API_CONTRACT_M3.md`. Lint chưa chạy. |
| 04/12/2026 | Android Agent (M3 contract sync) | Đồng bộ với Backend `REST_API_CONTRACT_M3.md` (m3-final @ 4b93eb8): PATCH profile `dateOfBirth`, phản hồi lồng `profile` + `verified/mysqlSynced`, photo `sizeBytes/sha256/storedAt`, JPEG `FF D8 FF`, GET photo `Accept` + kiểm `X-Photo-Sha256`, `CARD_WRITE_VERIFY_FAILED` (giữ phiên), `chipPhoto=NONE`, `CARD_RESPONSE_INVALID`, 415/406. Test 317/317. Android READY; E2E BLOCKED: Backend 8080 chưa chạy m3-final (probe 404/405). Xem `docs/handoffs/M3_ANDROID_CONTRACT_SYNC_RESULT.md`. |
