# M2C — ANDROID: QUẢN LÝ HỒ SƠ SINH VIÊN & CẤP TÀI KHOẢN STUDENT — KẾT QUẢ

- Ngày: 04/12/2026 · Nhánh: `feature/m2c-student-accounts` (local, chưa push)
- Backend DEV: `C:\Users\Acer\IdeaProjects\SmartLibrary` @ `2539fed` (READ-ONLY), chạy từ IntelliJ (PID 36976, khởi động 14:39), MySQL `smart_library`, `http://localhost:8080`
- Emulator: `emulator-5554` (Pixel_4_XL, API 33), APK debug cờ mặc định (`remoteAuth/Students/CardSession/CardPin/CardIssue/Users = true`)
- **Kết luận: PASS** (cả 4 mức dưới đây). Không chạm thẻ/JCIDE/`cards`/`card_operations`.

| Mức | Kết quả |
|---|---|
| Code đã triển khai | ✅ `POST /api/v1/users` (STUDENT) + màn "Cấp tài khoản" + trạng thái tài khoản ở chi tiết/danh sách |
| Unit / Mock HTTP | ✅ PASS — 222/222 (`assembleDebug testDebugUnitTest`), +26 test mới |
| Android → Backend thật | ✅ PASS — `POST /students` 201, `POST /users` 409 (trùng) và 201, hồ sơ liên kết `userId` |
| Luồng STUDENT login E2E | ✅ PASS — đăng xuất ADMIN → đăng nhập `m2acc01` → màn STUDENT; `auth/me` STUDENT/studentId 6; `students/me` đúng hồ sơ |

---

## 1. Audit tạo hồ sơ sinh viên (không cần sửa)

| Điểm kiểm | Kết quả | Bằng chứng |
|---|---|---|
| Bấm Lưu gửi POST thật | ✅ `PatronFormFragment.saveRemote` → `PatronViewModel.create` → `RepositoryProvider.readers()` = `RemoteStudentRepository` (cờ `REMOTE_STUDENTS`) → `POST /api/v1/students`. `MockReaderRepository` chỉ dùng khi `remoteStudents=false`. | Mã nguồn + `RemoteStudentRepositoryTest.create_*` |
| Backend trả 201 | ✅ | `createdAt` = `2026-12-04T08:17:12.736Z` = đúng giây bấm Lưu (15:17:12 +07) |
| Lưu trong MySQL | ✅ `GET /api/v1/students?keyword=M2ACC01` (REST, ADMIN) trả id 6 | `student_after_create.json` (scratchpad) |
| Danh sách refresh từ Backend | ✅ Khi quay về, `PatronListFragment` dựng lại view → `observeData(ls::reload)` (LiveData có giá trị ban đầu) → `vm.search` → `GET /students`. Không thêm phần tử cục bộ. Caption "Hiển thị 5 / 5 bạn đọc" lấy từ `page.totalElements` của Backend. | UI dump 15:17:25 |
| Đóng/mở lại app vẫn còn | ✅ `am force-stop` → mở lại → đăng nhập ADMIN → Bạn đọc: M2ACC01 vẫn ở đầu danh sách | UI dump 15:18:38 |

## 2. Cấp tài khoản STUDENT — code đã triển khai

| Thành phần | Nội dung |
|---|---|
| `network/dto/StudentAccountBody` | Body `{"username","password","role":"STUDENT","studentId"}`. **Role cố định** — không có tham số role, test chèn `x","role":"ADMIN` vào mật khẩu vẫn ra `STUDENT`. Mật khẩu từ `char[]` → byte (escape JSON RFC 8259, không qua `String`/Gson), `wipe()` sau phản hồi, `isOneShot()=true` (OkHttp không gửi lại), `toString()` = `[REDACTED]`. |
| `network/dto/UserResponse`, `model/StudentAccount` | Khớp `UserResponse` Backend; không có mật khẩu/hash. |
| `ApiService.createUser` | `POST api/v1/users`. |
| `repository/UserAccountRepository` + `remote/RemoteUserAccountRepository` | Ghi đè `char[]` của người gọi ngay sau khi dựng body (kể cả lỗi). |
| `RepositoryProvider.userAccounts()` | Cờ mới `smartlib.remoteUsers` (mặc định `true`, cần `remoteStudents`). Demo → `null` → không hiện chức năng. |
| `viewmodel/StudentAccountFlow` (Java thuần) | Trạng thái `LOADING → EDITING → SENDING → CREATED`; `REJECTED` (4xx, sửa rồi gửi lại); `CHECKING/UNCERTAIN` (mạng/5xx); `LINKED` (đã có tài khoản); `LOAD_FAILED`. Kiểm client theo `CreateUserRequest`: username `^[A-Za-z0-9._-]{3,80}$`, mật khẩu ≥ 8 ký tự và ≤ 72 byte UTF-8 (BCrypt), nhập lại khớp. Một POST tại một thời điểm. |
| Lỗi chưa xác định | Mạng/5xx/phản hồi lạ → **không gửi lại POST**; chỉ `GET /students/{id}`: `userId` ≠ null → `LINKED` ("đã liên kết, xác nhận bằng đọc lại hồ sơ"); `userId` null → `REJECTED` (Backend tạo tài khoản + liên kết trong một transaction → chưa có gì, người dùng có thể tự gửi lại); GET lỗi → `UNCERTAIN`, chỉ có nút "Kiểm tra lại". Backend chặn hồ sơ thứ hai (`STUDENT_ALREADY_LINKED`) nên gửi lại do người dùng không thể tạo hai tài khoản cho một sinh viên. |
| Map lỗi | 409 `USERNAME_ALREADY_EXISTS` → ô tên "Tên đăng nhập đã tồn tại"; 409 `STUDENT_ALREADY_LINKED` → `LINKED`; 400 `VALIDATION_FAILED` → `fieldErrors` username/password tại ô; `PASSWORD_TOO_LONG` → ô mật khẩu; 404 `STUDENT_NOT_FOUND`; 401 → hết phiên đăng nhập (toàn cục); 403. |
| `ui/admin/reader/StudentAccountFragment` (nav `studentAccount`, `access=ADMIN`) | Thẻ hồ sơ (MSSV, họ tên, trạng thái tài khoản), "Vai trò: STUDENT (cố định)", tên đăng nhập (gợi ý MSSV chữ thường), mật khẩu ban đầu ×2 (`TYPE_TEXT_VARIATION_PASSWORD`, nút hiện/ẩn, `setSaveEnabled(false)`, `IMPORTANT_FOR_AUTOFILL_NO`), FLAG_SECURE khi màn mở, xoá ô mật khẩu sau khi gửi và khi rời màn. Thành công → tên đăng nhập/vai trò/trạng thái/mã tài khoản, nút Xong. |
| `PatronDetailFragment` | "Tài khoản đăng nhập: Đã có / Chưa có tài khoản"; nút **"Cấp tài khoản"** khi `userId` null; "Sinh viên đã có tài khoản đăng nhập (STUDENT)" khi đã có. Danh sách: pill "Có / Chưa có tài khoản" (đã có từ Phase 1). |
| `StudentAccountViewModel`, `MainActivity` (`studentAccount` thuộc màn dữ liệu thật, không banner mô phỏng), `nav_graph.xml` | |

Không lưu/log mật khẩu: không có `Log.*`, không SharedPreferences, không DB, không nằm trong LiveData/`savedInstanceState`.

## 3. Kiểm thử

### 3.1 Unit / Mock HTTP — PASS

`JAVA_HOME=".../Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL, 222/222** (trước: 196).

| Suite | Số test | Nội dung |
|---|---|---|
| `StudentAccountFlowTest` (unit) | 12 | đã liên kết → không form; tải lỗi; thành công 1 POST, username trim, xoá `char[]`, không gửi chồng, hồ sơ cập nhật `userId`; validation client chặn request; giới hạn 72 byte UTF-8; 409 trùng → ô tên, gửi lại được; 409 đã liên kết; 400 fieldErrors; mạng → GET hồ sơ đã liên kết → LINKED, không POST lại; 503 → hồ sơ chưa liên kết → cho gửi lại thủ công; GET lỗi → UNCERTAIN, chặn gửi tới khi kiểm lại |
| `StudentAccountBodyTest` (unit) | 4 | 4 trường, role STUDENT; escape `"` `\` điều khiển/Unicode/emoji; chèn JSON qua mật khẩu không đổi role; wipe/redact/one-shot |
| `RemoteUserAccountRepositoryTest` (MockWebServer) | 10 | 201 (path, Basic Auth, body, xoá mật khẩu người gọi); 409 trùng; 409 đã liên kết; 400 fieldErrors; 401 → hết phiên; mất kết nối sau khi gửi → đúng 1 request (không retry ngầm); flow + repo thật: GET→POST 201 (2 request); POST rớt → GET hồ sơ liên kết → LINKED (3 request); 500 → GET chưa liên kết → cho gửi lại (3 request); 409 trùng → không GET thêm |

Lint: **không chạy** (từng treo do thiếu RAM) — không kết luận lint pass.

### 3.2 Android → Backend thật (Emulator) — PASS

Dữ liệu demo mới: sinh viên **M2ACC01** "Sinh Vien Tai Khoan Demo" (ASCII vì `adb input text` không gõ được dấu), 20/06/2005, "Demo M2 CNTT"; tài khoản **`m2acc01`**. Mật khẩu ban đầu sinh ngẫu nhiên (17 ký tự), lưu **ngoài repo** tại `C:\Users\Acer\.smartlib-m2acc01-account.env` (`M2ACC_USER`, `M2ACC_PASS`) — bàn giao cho Project Lead, không in ra.

| Giờ (+07) | Bước | Kết quả |
|---|---|---|
| 15:15 | Đăng nhập ADMIN (`/auth/me`) | Màn thủ thư |
| 15:16 | Bạn đọc | "Hiển thị 4 / 4" (DEV0001 có tài khoản; E2E1203A, M2DEMO01, M2DEMO02 chưa) |
| 15:17:12 | Thêm bạn đọc → Lưu | `POST /students` **201**, id 6; danh sách "5 / 5", M2ACC01 "Chưa có tài khoản" |
| 15:17–15:18 | force-stop → mở lại → đăng nhập → Bạn đọc | M2ACC01 vẫn còn |
| 15:18 | Chi tiết M2ACC01 | "Tài khoản đăng nhập: Chưa có tài khoản" + nút "Cấp tài khoản" |
| 15:19 | Mật khẩu nhập lại không khớp | Lỗi tại ô, **không gửi request** |
| 15:21:40 | Tên đăng nhập = tài khoản STUDENT có sẵn | `POST /users` **409** `USERNAME_ALREADY_EXISTS` → "Tên đăng nhập đã tồn tại"; ô mật khẩu đã xoá. Hồ sơ DEV0001 vẫn `userId` 4, M2ACC01 vẫn chưa liên kết |
| 15:22:19 | `m2acc01` + mật khẩu ban đầu | `POST /users` **201** → "Đã cấp tài khoản": `m2acc01` / STUDENT / ACTIVE / mã 5 |
| 15:22 | Xong → chi tiết → danh sách | "Đã có tài khoản"; pill "Có tài khoản" (GET mới) |
| — | REST `GET /students/6` (ADMIN) | `userId: 5`, `updatedAt 08:22:20.154Z` |

### 3.3 Luồng STUDENT login E2E — PASS

| Giờ | Bước | Kết quả |
|---|---|---|
| 15:23–15:24 | Hồ sơ thủ thư → Đăng xuất | Về màn Đăng nhập |
| 15:24:12 | Đăng nhập `m2acc01` | Màn STUDENT "Xin chào, Sinh Vien Tai Khoan Demo" |
| 15:24:49 | Tab Hồ sơ (`GET /students/me`) | MSSV M2ACC01, họ tên, 20/06/2005, Demo M2 CNTT, tên đăng nhập m2acc01 |
| — | REST bằng tài khoản STUDENT | `GET /auth/me` → `{"id":5,"username":"m2acc01","role":"STUDENT","status":"ACTIVE","studentId":6}`; `GET /students/me` → id 6, M2ACC01, `userId` 5; `GET /students` → **403**; `POST /users` → **403** |

### 3.4 Kiểm rò rỉ mật khẩu

Đếm số lần xuất hiện giá trị mật khẩu thật (không in giá trị): logcat **0**, `shared_prefs`/`databases` của app **0**, repo (tracked + untracked) **0**, scratchpad **0**; mật khẩu thử `abcdefgh1` trong logcat **0**. `screencap` khi màn Cấp tài khoản mở = 0 byte (FLAG_SECURE).

Ghi chú: `uiautomator dump` trên Emulator trả nguyên văn chữ trong ô mật khẩu (`password="true"`) — hành vi giống hệt ô mật khẩu màn Đăng nhập có sẵn, do API trợ năng của Emulator, không phải ô hiển thị chữ thường.

## 4. Mọi API thật đã gọi (lượt M2C)

| API | Nguồn | Số lần / kết quả |
|---|---|---|
| `GET /api/v1/auth/me` | curl ADMIN (kiểm trước) · app (login ADMIN ×2, STUDENT ×1) · curl STUDENT | 200 |
| `GET /api/v1/students?keyword=…` / `?size=…` | curl ADMIN (kiểm trước/sau, chỉ đọc) · app (danh sách) | 200 |
| `POST /api/v1/students` | app | **1 lần → 201** (M2ACC01, id 6) |
| `GET /api/v1/students/{id}` | app (chi tiết, màn Cấp tài khoản) · curl ADMIN `/students/6` | 200 |
| `POST /api/v1/users` | app | **2 lần**: 409 `USERNAME_ALREADY_EXISTS` (không ghi), 201 (`m2acc01`, user 5) |
| `GET /api/v1/students/me` | app (STUDENT) · curl STUDENT | 200 |
| `GET /api/v1/students`, `POST /api/v1/users` | curl STUDENT (kiểm phân quyền, body rỗng) | 403 ×2 (không ghi) |

Không gọi: Card Session, VERIFY_PIN, profile, ISSUE, reconcile, `PATCH /users/{id}/status`. Không sửa MySQL trực tiếp, không reset JCIDE, không gửi APDU.

## 5. Blocker / còn lại

1. **Khoá/mở tài khoản (A04)** — `PATCH /api/v1/users/{id}/status` có trên Backend nhưng chưa có UI; Backend **chưa có `GET /users`** nên Android không biết `userId` → username/status của hồ sơ (chỉ có `StudentResponse.userId`). Đề xuất Backend thêm `username`/`accountStatus` vào `StudentResponse` hoặc `GET /users/{id}`.
2. **Đặt lại mật khẩu** — Backend chưa có endpoint; nếu sinh viên quên mật khẩu ban đầu chỉ quản trị Backend xử lý được.
3. **Đường mất kết nối/5xx khi cấp tài khoản** — chỉ kiểm bằng unit + MockWebServer, chưa tái hiện trên Backend thật (cần ngắt mạng giữa chừng).
4. Lỗi giao diện tìm thấy khi E2E: sau 201, thẻ hồ sơ trên màn Cấp tài khoản vẫn ghi "Chưa có tài khoản" (dữ liệu cũ). **Đã sửa** (`StudentAccountFlow` cập nhật `userId`), kiểm bằng unit test; chưa chạy lại trên Emulator (cần một hồ sơ chưa có tài khoản khác).
5. Banner "CHẾ ĐỘ MÔ PHỎNG" vẫn hiện ở trang chủ STUDENT/ADMIN (đúng: các khối thẻ/mượn còn mock).
6. Lint chưa chạy.

## 6. Git

- Nhánh `feature/m2c-student-accounts` (từ `b9968bc`), commit local, **chưa push**. Commit: xem `git log` (code + test; docs).
