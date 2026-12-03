# ANDROID PHASE 1 — REAL BACKEND INTEGRATION REPORT

> **Ngày:** 03/12/2026 · **Phạm vi:** Milestone 1 (HTTP Basic Auth), Milestone 2 (Student Profile), Milestone 3 (Admin Student Management).
> **Ngoài phạm vi (không đụng):** Card Reader, VERIFY_PIN, Applet/APDU, Borrow/Return, Backend, Database.
> **Đối chiếu hợp đồng:** source Backend `C:\Users\Acer\IdeaProjects\SmartLibrary` (chỉ đọc) — `AuthController`, `StudentController`, DTO, `SecurityConfig`, `RestAuthenticationEntryPoint`, `ErrorCode`, `GlobalExceptionHandler`, `ApiResponse/ApiError/PageMeta`, `StudentService.SORTABLE`, `StudentSpecifications`, `application.yaml`; và JSON mẫu trong `BACKEND_IMPLEMENTATION_REPORT.md`.

## Trạng thái tổng

| Hạng mục | Trạng thái |
|---|---|
| Auth (U01/A01), Student Profile (U03), Student Management (A02/A03), Basic client (S02) | **IMPLEMENTED — UNVERIFIED REAL BACKEND** |
| Lý do chưa "REAL BACKEND INTEGRATED" | Backend không chạy trên máy khi kiểm tra (`curl http://localhost:8080/api/v1/auth/me` → không kết nối); không có tài khoản test (admin đầu tiên tạo qua biến môi trường `SMARTLIB_ADMIN_*`); emulator `emulator-5554` ở trạng thái `offline` |
| Bằng chứng hiện có | Unit test + **Mock HTTP test (MockWebServer)** dùng nguyên cấu trúc JSON của Backend; compile + assembleDebug thành công |

---

## 1. Các chức năng đã hoàn thành (code)

1. **Đăng nhập HTTP Basic** — username/password → `GET /api/v1/auth/me`; vai trò lấy từ Backend; ADMIN → `adminHome`, STUDENT → `studentHome`. Bỏ chọn vai trò và bỏ điền sẵn tài khoản ở chế độ Remote.
2. **Xử lý lỗi đăng nhập** — 401 `INVALID_CREDENTIALS` / `ACCOUNT_LOCKED` / `ACCOUNT_DISABLED` với thông điệp riêng; mất kết nối → `NETWORK`; vai trò lạ → `UNSUPPORTED_ROLE`; body `status != ACTIVE` bị từ chối phòng thủ. Sai thông tin → xóa ô mật khẩu.
3. **Ánh xạ vai trò** — `Role.fromBackend`: `ADMIN`→`ADMIN`, `STUDENT`→`USER` (enum UI cũ giữ nguyên để không phá ~18 chỗ dùng).
4. **Quản lý credentials** — `CredentialStore` (RAM), lưu **sau khi** `/auth/me` trả 200; `BasicAuthInterceptor` chỉ gắn header cho đúng scheme+host+port Backend; logout xóa credentials + phiên; đăng nhập lại xóa credentials cũ trước khi gửi.
5. **Hết phiên** — 401 ở bất kỳ API nào sau khi đăng nhập (ví dụ admin vừa khóa tài khoản) → xóa credentials, `SessionManager.expire()`, `MainActivity` đưa về Login + snackbar.
6. **Hồ sơ sinh viên** — `ProfileFragment` (SV) gọi `GET /api/v1/students/me` (Backend xác định theo tài khoản, không dùng id client). Họ tên từ `/students/me` làm tên hiển thị ở Trang chủ.
7. **Danh sách sinh viên (ADMIN)** — `GET /api/v1/students` với `keyword`, `hasAccount` (chip "Có/Chưa có tài khoản"), `page`, `size=20`; phân trang phía Backend (tải thêm khi cuộn gần cuối), debounce tìm kiếm 350 ms, bỏ phản hồi cũ về muộn (generation counter), trạng thái Loading/Empty/Error/Success, caption "Hiển thị x / tổng".
8. **Chi tiết sinh viên** — `GET /api/v1/students/{id}`; 404 hiển thị lỗi; phần Thẻ/Mượn hiển thị ghi chú "chưa tích hợp Backend" (không ghép dữ liệu mock vào hồ sơ thật).
9. **Thêm / sửa sinh viên** — `POST` (201) và `PATCH` (chỉ gửi trường đã đổi; không PUT). Validate client theo ràng buộc Backend; `fieldErrors` của Backend hiển thị tại từng trường; 409 → lỗi tại ô MSSV. MSSV khóa khi sửa.
10. **Envelope & lỗi HTTP** — `ApiEnvelope{data,page,error}`; `RemoteCalls` đọc error body cho 400/401/403/404/409/422/5xx, phân biệt lỗi mạng.
11. **Bảo mật mạng** — cleartext HTTP chỉ ở bản **debug** cho `10.0.2.2`/`localhost`/`127.0.0.1`; release bắt buộc HTTPS (Gradle `require` + kiểm tra runtime).
12. **Cấu hình theo module** — `smartlib.remoteAuth`, `smartlib.remoteStudents` (Gradle property → `BuildConfig`); các module khác giữ Mock. Banner **"CHẾ ĐỘ MÔ PHỎNG"** trên màn dùng mock khi đăng nhập Remote.

## 2. REST API đã tích hợp

| Method | Endpoint | Quyền (Backend) | Android | Backend verified |
|---|---|---|---|---|
| GET | `/api/v1/auth/me` | ADMIN, STUDENT | `RemoteAuthRepository.login` | Source + MockWebServer |
| GET | `/api/v1/students/me` | STUDENT | `RemoteStudentRepository.me`, `RemoteAuthRepository` | Source + MockWebServer |
| GET | `/api/v1/students` | ADMIN | `RemoteStudentRepository.search` / `list` | Source + MockWebServer |
| GET | `/api/v1/students/{id}` | ADMIN | `RemoteStudentRepository.get` | Source + MockWebServer |
| POST | `/api/v1/students` | ADMIN | `RemoteStudentRepository.create` | Source + MockWebServer |
| PATCH | `/api/v1/students/{id}` | ADMIN | `RemoteStudentRepository.update` | Source + MockWebServer |

**Không tạo endpoint mới.** Đã xóa `POST api/auth/login` + `LoginRequest` (không tồn tại trên Backend).

## 3. Màn hình chuyển sang dữ liệu thật (khi `REMOTE_*` bật — mặc định ở debug)

| Màn | Dữ liệu thật | Còn mock |
|---|---|---|
| `LoginFragment` | Toàn bộ | — |
| `ProfileFragment` (SV) | Hồ sơ `/students/me` | Menu dẫn sang Thẻ/Ví/Lịch sử (màn đích có banner mô phỏng) |
| `ProfileFragment` (Thủ thư) | Tên đăng nhập, vai trò, trạng thái từ `/auth/me` | — |
| `PatronListFragment` | Toàn bộ | — |
| `PatronDetailFragment` | Hồ sơ | Thẻ/Mượn: ẩn, thay bằng ghi chú |
| `PatronFormFragment` | Toàn bộ | — |
| `StudentHomeFragment`, `AdminHomeFragment` | Tên hiển thị | Toàn bộ số liệu (banner mô phỏng) |

## 4. DTO Request/Response

| DTO | Trường | Ghi chú |
|---|---|---|
| `AccountResponse` | `id, username, role, status, studentId` | `studentId` null với ADMIN |
| `StudentResponse` | `id, studentCode, fullName, dateOfBirth (yyyy-MM-dd), classDepartment, avatarUrl, userId, createdAt, updatedAt (ISO Instant)` | Map sang `model/Reader` (thêm trường mới; `faculty` = `classDepartment` để UI cũ hiển thị) |
| `CreateStudentRequest` | `studentCode, fullName, dateOfBirth?, classDepartment?, avatarUrl?` | Gson bỏ trường null |
| `UpdateStudentRequest` | `fullName?, dateOfBirth?, classDepartment?, avatarUrl?` | Không có `studentCode`; null = giữ nguyên |
| `ApiEnvelope<T>` | `data`, `page{number,size,totalElements,totalPages}`, `error{code,message,requestId,fieldErrors[{field,message}]}` | Khớp `common.api.ApiResponse` |
| `model/Page<T>`, `model/StudentQuery` | trang kết quả; tham số tìm kiếm + whitelist sort `studentCode|fullName|classDepartment|createdAt` | sort sai bị chặn ở client |
| `model/Result<T>` | thêm `httpStatus`, `fieldErrors`, code `NETWORK`, `BAD_RESPONSE` | |

## 5. Cơ chế Basic Auth

```
LoginFragment → AuthViewModel → RemoteAuthRepository
   store.clear(); session.end()
   GET /api/v1/auth/me  [Authorization: Basic base64(user:pass) — header tường minh]
     ├─ 2xx + role hợp lệ + ACTIVE → store.set(header) → (STUDENT) GET /students/me → session.start(user)
     └─ lỗi → Result{code=error.code, httpStatus}; KHÔNG lưu gì
Mọi request sau → BasicAuthInterceptor: gắn header nếu store có & cùng origin Backend & request chưa có header
401 giữa phiên → RemoteCalls → RepositoryProvider.onSessionRejected → store.clear + SessionManager.expire → MainActivity → Login
Logout → store.clear + session.end (Backend không có endpoint logout)
```

- Không JWT/token/refresh. Không lưu xuống đĩa (không SharedPreferences, không Keystore) → tắt app phải đăng nhập lại.
- Không `HttpLoggingInterceptor`, không log header/mật khẩu; `CredentialStore.toString()` không lộ giá trị.
- Header mã hóa UTF-8 (`Credentials.basic(u, p, UTF_8)`) — khớp Spring Security mặc định.

## 6. Cách chạy Android với Spring Boot local

1. Chạy Backend (theo `BACKEND_IMPLEMENTATION_REPORT.md`): MySQL đang chạy, đặt `DB_PASSWORD`; lần đầu tạo admin: `SMARTLIB_BOOTSTRAP_ADMIN=true SMARTLIB_ADMIN_USERNAME=<tên> SMARTLIB_ADMIN_PASSWORD=<mật khẩu> DB_PASSWORD=<...> java -jar SmartLibrary.jar` (rồi tắt cờ bootstrap). Backend nghe `:8080`.
2. Kiểm tra từ máy host: `curl -u <admin>:<mật khẩu> http://localhost:8080/api/v1/auth/me`.
3. Build Android (mặc định Remote Auth + Students, base URL `http://10.0.2.2:8080/`):
   `JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew assembleDebug`
   - Thiết bị thật trong LAN: `-Psmartlib.debugApiUrl=http://<IP-máy-host>:8080/` **và** thêm IP đó vào `app/src/debug/res/xml/network_security_config.xml` (mặc định chỉ cho phép host local).
   - Chế độ Demo hoàn toàn (không cần Backend): `-Psmartlib.remoteAuth=false`.
   - Chỉ Remote Auth, Sinh viên dùng mock: `-Psmartlib.remoteStudents=false`.
4. Tạo tài khoản sinh viên để thử U03: `POST /api/v1/students` (qua app) rồi `POST /api/v1/users {username,password,role:"STUDENT",studentId}` (Android chưa có màn này — dùng curl/Postman).

## 7. File đã tạo / sửa

**Tạo mới**
- `app/src/main/java/com/smartlibrary/app/network/CredentialStore.java`, `BasicAuthInterceptor.java`
- `app/src/main/java/com/smartlibrary/app/network/dto/AccountResponse.java`, `StudentResponse.java`, `CreateStudentRequest.java`, `UpdateStudentRequest.java`
- `app/src/main/java/com/smartlibrary/app/repository/remote/RemoteCalls.java`, `RemoteAuthRepository.java`, `RemoteStudentRepository.java`
- `app/src/main/java/com/smartlibrary/app/model/Page.java`, `StudentQuery.java`
- `app/src/main/res/xml/network_security_config.xml`, `app/src/debug/res/xml/network_security_config.xml`
- Test: `app/src/test/java/com/smartlibrary/app/repository/remote/{RemoteAuthRepositoryTest, RemoteStudentRepositoryTest, Await, BackendJson}.java`, `network/BasicAuthInterceptorTest.java`, `utils/FmtIsoTest.java`
- `docs/ANDROID_PHASE1_IMPLEMENTATION_REPORT.md`

**Sửa**
- Build: `app/build.gradle.kts` (buildConfig, cờ `REMOTE_*`, `API_BASE_URL` theo build type, MockWebServer test dep), `gradle/libs.versions.toml` (okhttp 3.14.9 cho mockwebserver)
- `AndroidManifest.xml` (`networkSecurityConfig`), `res/layout/activity_main.xml` (`sim_banner`), `res/layout/fragment_login.xml` (id `role_toggle`), `res/values/strings.xml`
- `MainActivity` (banner, hết phiên), `network/{ApiClient, ApiConfig, ApiEnvelope, ApiService}`, `model/{Reader, Result, Role, UserAccount}`, `repository/{AuthRepository, ReaderRepository, RepositoryProvider}`, `repository/mock/MockReaderRepository`, `repository/remote/RemoteBookRepository` (dùng `RemoteCalls`), `ui/auth/LoginFragment`, `ui/admin/reader/{PatronList, PatronDetail, PatronForm}Fragment`, `ui/common/ProfileFragment`, `ui/components/ListScreen` (debounce, tải thêm, caption), `utils/{SessionManager, Fmt}` (Fmt: chỉ thêm hàm ngày ISO), `viewmodel/PatronViewModel`
- Docs: `ANDROID_IMPLEMENTATION_STATUS.md`, `ANDROID_API_INVENTORY.md`, `ANDROID_PROJECT_CONTEXT.md`, `ANDROID_SCREEN_FLOW_MAP.md`, `AGENTS.md`

**Xóa:** `network/dto/LoginRequest.java` (endpoint không tồn tại).

**Không đụng:** Card Reader (`ReaderFragment`, `ReaderDeviceViewModel`), `CardRepository`/`MockCardRepository`, wizard PIN/PUK, Borrow/Return, `demo/MockBackend`, applet/APDU. Các thay đổi chưa commit từ đợt đồng bộ UI trước (17 file + file mới) được giữ nguyên; không reset/checkout.

## 8. Kết quả build/test (chạy thật trên máy, 03/12/2026)

| Bước | Lệnh | Kết quả |
|---|---|---|
| Compile | `./gradlew compileDebugJavaWithJavac` | ✅ thành công |
| Unit test | `./gradlew testDebugUnitTest` | ✅ **39/39 pass** — LibraryRulesTest 6, RemoteAuthRepositoryTest 12, RemoteStudentRepositoryTest 15, BasicAuthInterceptorTest 4, FmtIsoTest 2 |
| Assemble (Remote) | `./gradlew assembleDebug` | ✅ `app-debug.apk`; BuildConfig `REMOTE_AUTH=true`, `REMOTE_STUDENTS=true`, `API_BASE_URL=http://10.0.2.2:8080/` |
| Assemble (Demo) | `./gradlew -Psmartlib.remoteAuth=false assembleDebug` | ✅ (mock flows vẫn biên dịch; APK cuối cùng đã build lại ở chế độ Remote) |
| Lint | — | ⛔ **không chạy** (lần trước treo do máy còn ~0,5 GB RAM). **Không kết luận lint pass.** |
| Real Backend integration | `curl http://localhost:8080/api/v1/auth/me` | ⛔ không kết nối — Backend không chạy |
| Emulator UI test / điều hướng ADMIN-STUDENT thủ công | `adb devices` | ⛔ `emulator-5554 offline` — chưa kiểm tra trên thiết bị |
| Secrets | grep diff | Không có mật khẩu/secret mới trong source; `DemoCredentials` (đã có trước, chỉ Chế độ Demo) không được dùng ở Remote |

**Phân loại test:** Unit test (logic thuần: role mapping, sort whitelist, Fmt, interceptor origin) · **Mock HTTP test** (MockWebServer, JSON Backend thật) · Real Backend integration: **0** · Android Emulator UI test: **0**.

Các ca bắt buộc trong prompt đều có test MockWebServer: login ADMIN/STUDENT, sai mật khẩu 401, LOCKED/DISABLED, role mapping, logout xóa credentials, request sau logout không có `Authorization`, server không truy cập được; GET students, phân trang, tìm kiếm, tạo 201, trùng MSSV 409, validation 400 + fieldErrors, 404, STUDENT gọi API ADMIN 403, `/students/me`; thêm: PATCH chỉ gửi trường đổi, 401 giữa phiên kết thúc phiên, 500 kèm requestId, body không phải JSON, credentials không gửi sang host khác.

## 9. Chức năng vẫn dùng mock (có banner "CHẾ ĐỘ MÔ PHỎNG")

Trang chủ SV/Thủ thư (số liệu), Khám phá/Chi tiết sách, Sách của tôi, Lịch sử mượn, Thẻ thư viện SV, Ví & giao dịch, Đầu đọc thẻ ảo, Phát hành/Gia hạn/Đổi PIN/PUK/Hủy thẻ, Hồ sơ thẻ & ảnh, Mượn/Trả, Nạp tiền/Phạt, Tài chính, Kho sách/Bản sao, Nhật ký giao dịch, Đối soát, Thông báo.
- Luồng Phát hành thẻ (mô phỏng) chọn bạn đọc từ **bộ dữ liệu demo** (`RepositoryProvider.demoReaders()`), không lấy SV thật, để không tạo thẻ giả gắn với hồ sơ thật.
- Khi SV thật đăng nhập, các màn Thẻ/Mượn/Ví tra mock theo `studentId` thật → thường hiện "chưa có thẻ"/rỗng; đây là dữ liệu mô phỏng, không phản ánh Backend.

## 10. Vấn đề cần Backend xác nhận

1. **Danh sách endpoint chính thức:** prompt nói 13 API, source hiện có 16 mapping (auth 1, users 2, students 5, cards 4, virtual-readers 1, card-sessions 3).
2. **Xóa giá trị bằng PATCH:** null = giữ nguyên → không thể xóa `dateOfBirth/classDepartment/avatarUrl`. Gửi `""` có được chấp nhận không? (Android hiện chặn và báo tại trường.)
3. **Tài khoản & dữ liệu thử nghiệm** cho integration test thật (không đưa mật khẩu vào repo).
4. `keyword` = tiền tố MSSV (viết hoa) **hoặc** chứa trong họ tên (đọc từ `StudentSpecifications`) — xác nhận đây là hành vi chính thức.
5. Backend tự viết hoa `studentCode` — Android cũng viết hoa trước khi gửi; xác nhận.
6. `max-page-size: 100` — Android dùng 20/trang.
7. Endpoint/luồng **tạo tài khoản đăng nhập cho SV** (`POST /users`) có cần màn Android ở Phase 2 không (A04).
8. Domain HTTPS cho bản release (`smartlib.releaseApiUrl`).
9. Đọc 401 `AUTHENTICATION_REQUIRED` vs `INVALID_CREDENTIALS` giữa phiên: Android coi mọi 401 sau đăng nhập là hết phiên — đúng ý Backend?

## 11. Roadmap Phase 2

| Ưu tiên | Việc |
|---|---|
| P0 | Chạy Backend + MySQL, tạo tài khoản test, kiểm thử thật 6 API trên emulator → nâng nhãn lên `REAL BACKEND INTEGRATED` khi có bằng chứng |
| P0 | Chạy lint khi đủ RAM (đóng bớt ứng dụng / tăng `org.gradle.jvmargs`) |
| P1 | A04 Quản lý tài khoản: `POST /users`, `PATCH /users/{id}/status` |
| P1 | Metadata thẻ (không cần Simulator): `GET /students/{id}/cards`, `GET /cards`, `GET /cards/{id}`, `GET /cards/{id}/operations` → `CardListFragment`, `PatronDetail` (phần thẻ), `MyCardFragment` (chỉ metadata) |
| P1 | UI lọc `classDepartment` + chọn sắp xếp trên danh sách SV; Instrumented/Espresso test cho Login & Patron |
| P2 (khi Simulator sẵn sàng) | `virtual-readers`, `card-sessions` (open/status/close) cho `ReaderFragment` — theo APDU Contract, không gửi APDU từ Android |
| P2 | Tùy chọn "ghi nhớ đăng nhập" bằng Android Keystore (nếu nhóm yêu cầu) |
