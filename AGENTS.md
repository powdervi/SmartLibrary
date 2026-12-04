# AGENTS.md — Smart Library Android

Android client (Java + XML, MVVM, Single Activity) của đồ án **Smart Library — hệ thống thẻ thư viện thông minh dùng Java Card**. Một app cho hai role `ADMIN` (thủ thư) và `STUDENT` (sinh viên). Trả lời người dùng bằng tiếng Việt.

## Đọc trước khi làm

1. **Luôn đọc** [`docs/ANDROID_PROJECT_CONTEXT.md`](docs/ANDROID_PROJECT_CONTEXT.md).
2. **Luôn kiểm tra** [`docs/ANDROID_IMPLEMENTATION_STATUS.md`](docs/ANDROID_IMPLEMENTATION_STATUS.md) để biết chức năng đang ở trạng thái nào.
3. Khi sửa networking/DTO/repository: đọc [`docs/ANDROID_API_INVENTORY.md`](docs/ANDROID_API_INVENTORY.md) (đặc biệt §5 Contract Conflicts).
4. Khi sửa navigation/màn hình: đối chiếu [`docs/ANDROID_SCREEN_FLOW_MAP.md`](docs/ANDROID_SCREEN_FLOW_MAP.md).
5. Khi sửa Card Reader hoặc nghiệp vụ Smart Card: đọc [`SMART_LIBRARY_MASTER_SPEC_v1_1.md`](SMART_LIBRARY_MASTER_SPEC_v1_1.md) (bản chính thức, đồng bộ nguyên văn từ Backend `docs/spec/` @ `6ca55a2`; §3, §5, §8–9, §16 Change Log, Phụ lục A — APDU Contract v1.0 không đổi). Khối `[M2 v1.1 — ĐÃ DUYỆT]` là quyết định M2-D1…D13. REST M2: Backend `docs/contracts/REST_API_CONTRACT_M2_APPROVED.md` (FROZEN). [`SMART_LIBRARY_MASTER_SPEC_v1_0.md`](SMART_LIBRARY_MASTER_SPEC_v1_0.md) giữ làm lịch sử, không dùng để code.
6. Báo cáo audit gốc: [`docs/ANDROID_INITIAL_AUDIT.md`](docs/ANDROID_INITIAL_AUDIT.md).
7. Trạng thái tích hợp Backend mới nhất: [`docs/ANDROID_PHASE1_IMPLEMENTATION_REPORT.md`](docs/ANDROID_PHASE1_IMPLEMENTATION_REPORT.md).
8. Backend Spring Boot (chỉ đọc để đối chiếu hợp đồng, **không sửa**): `C:\Users\Acer\IdeaProjects\SmartLibrary` — xem `BACKEND_IMPLEMENTATION_REPORT.md`, controllers, `exception/ErrorCode`, `security/SecurityConfig`.

## Trạng thái tích hợp (03/12/2026 — Phase 1)

- **REST thật (IMPLEMENTED — UNVERIFIED REAL BACKEND):** Auth `GET /api/v1/auth/me`; Students `GET/POST /api/v1/students`, `GET/PATCH /api/v1/students/{id}`, `GET /api/v1/students/me`; Card Session (M1) `GET /api/v1/virtual-readers`, `POST/DELETE /api/v1/card-sessions`, `GET /api/v1/card-sessions/{id}/status` (GET_STATUS); M2 v1.0 APPROVED (Backend `6ca55a2`): `POST /card-sessions/{id}/verify-pin`, `GET /card-sessions/{id}/profile`, `POST /cards/issue`, `POST /cards/operations/{id}/reconcile` (MockWebServer). Chỉ có Mock HTTP/unit test, **chưa** chạy Backend thật.
- **Vẫn Mock (Chế độ mô phỏng, có banner):** Sách, Thẻ (metadata, gia hạn; ở Chế độ Demo cả phát hành, UNBLOCK/PUK, hồ sơ/ảnh — Remote đã có REST M3 FINAL cho UNBLOCK/SET_INFO/PHOTO, MOCK TESTED, chưa Backend thật), Mượn/Trả, Ví, Giao dịch, Đối soát.
- Cờ module: Gradle property `smartlib.remoteAuth`, `smartlib.remoteStudents`, `smartlib.remoteCardSession`, `smartlib.remoteCardPin`, `smartlib.remoteCardIssue`, `smartlib.remoteUsers`, `smartlib.remoteCardPinChange`, `smartlib.remoteCardUnblock`, `smartlib.remoteCardProfile`, `smartlib.remoteCardPhoto` (mặc định `true`) → `BuildConfig` → `ApiConfig.REMOTE_*`. Module mới: thêm cờ riêng, **không** bật `USE_MOCK=false` toàn cục.
- Khuôn Remote: `repository/remote/RemoteStudentRepository` + `RemoteCalls` (envelope `{data,page,error}`, `Result.code` = `error.code` Backend, `httpStatus`, `fieldErrors`). Test: MockWebServer với JSON lấy từ Backend (`app/src/test/.../repository/remote/BackendJson`).
- Credentials: `network/CredentialStore` (RAM) + `BasicAuthInterceptor` (chỉ origin Backend). Không thêm logging interceptor không redact.
- Card Session: `viewmodel/CardSessionLifecycle` (một phiên, một request, không polling/retry; DELETE khi Eject/đăng xuất/huỷ Activity). Hợp đồng chính thức: Backend `docs/contracts/REST_API_CONTRACT_CURRENT.md`.
- Phát hành thẻ: `viewmodel/IssueFlow` + `IssueRegistry` (key + PUK sinh một lần, PIN/PUK chỉ trong RAM, không gửi đồng thời, retry chỉ do người dùng với cùng key+body, UNKNOWN → đối soát). `PendingIssueStore` chỉ lưu `studentId|idempotencyKey|operationId` (không bí mật).
- Vai trò: Backend `STUDENT` ↔ app `Role.USER` qua `Role.fromBackend` duy nhất.

## Quy tắc bắt buộc

- Không tự thay đổi kiến trúc **Android → REST → Spring Boot → CardGateway → Java Card Simulator**.
- Android **không** gửi/parse APDU, không NFC, không WebSocket tới thẻ, không kết nối Simulator/MySQL trực tiếp, không RSA/ECC signature hay signed permit.
- Đăng nhập app bằng **HTTP Basic Auth** (`GET /api/v1/auth/me`), **không JWT/OAuth2/refresh token**. Basic ≠ PIN ≠ PUK.
- Không hardcode credentials hoặc kết quả nghiệp vụ ngoài lớp Chế độ Demo (`demo/*`, `repository/mock/*`, sau cờ `ApiConfig.USE_MOCK`). Không coi mock là đã tích hợp.
- Không tự sửa endpoint/DTO khi chưa xác minh hợp đồng với Backend; ghi xung đột vào `docs/ANDROID_API_INVENTORY.md`.
- Không log/lưu password, PIN, PUK (kể cả SharedPreferences thường, analytics, screenshot).
- Không tự retry giao dịch ghi khi kết quả chưa xác định (UNKNOWN); chuyển đối soát.
- Giữ Java + XML; không chuyển Kotlin/Compose; không đổi dependency/navigation ngoài phạm vi được giao.
- Không đánh dấu feature hoàn thành nếu chưa kiểm thử; dùng đúng nhãn status trong `ANDROID_IMPLEMENTATION_STATUS.md`.

## Build & test

```bash
JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest
# Chế độ Demo hoàn toàn (không cần Backend):
JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew -Psmartlib.remoteAuth=false assembleDebug
```

Lint (`lintDebug`) từng treo do thiếu RAM — nếu không hoàn thành, ghi rõ, **không** kết luận lint pass. Phân biệt: unit test / Mock HTTP test / Real Backend test / Emulator UI test; chỉ gắn nhãn `REAL BACKEND INTEGRATED` khi có bằng chứng chạy với Backend thật.

Ghi lại lệnh đã chạy và kết quả thật; nếu không chạy được (thiếu SDK/emulator/Backend) thì nói rõ blocker.

## Sau mỗi lần code

1. Cập nhật `docs/ANDROID_IMPLEMENTATION_STATUS.md` (status, Tested, Notes, nhật ký cuối file).
2. Cập nhật `ANDROID_API_INVENTORY.md` / `ANDROID_SCREEN_FLOW_MAP.md` / `ANDROID_PROJECT_CONTEXT.md` nếu API, navigation hay kiến trúc thay đổi.
3. Báo cáo: file đã đổi, API/INS liên quan, kết quả build/test, blocker.
4. Commit/push chỉ khi người dùng yêu cầu; làm trên nhánh tính năng, không commit secrets.
