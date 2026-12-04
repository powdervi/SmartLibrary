# ANDROID API INVENTORY — SMART LIBRARY

> **Cập nhật:** 03/12/2026 (Phase 1) · **Nguồn:** `app/src/main/java/com/smartlibrary/app/network/*`, `repository/*`, Master Spec §4–6, **source Backend** `C:\Users\Acer\IdeaProjects\SmartLibrary` (chỉ đọc: controllers, DTO, `SecurityConfig`, `ErrorCode`, `GlobalExceptionHandler`) và `BACKEND_IMPLEMENTATION_REPORT.md`.
> **Quy tắc:** Auth + Students đã đối chiếu với source Backend thật. Các endpoint còn lại vẫn theo Master Spec **[ĐỀ XUẤT]**. "Backend Verified = Source" nghĩa là khớp source/báo cáo Backend và có Mock HTTP test; **chưa** gọi thử Backend đang chạy.

### Nhãn trạng thái

| Nhãn | Ý nghĩa |
|---|---|
| **CODED (Retrofit)** | Có khai báo trong `ApiService` **và** có repository gọi tới |
| **DECLARED ONLY** | Có trong `ApiService` nhưng không repository nào gọi |
| **MOCK** | Chức năng có trong `*Repository` nhưng chỉ có bản `Mock*Repository` |
| **PLANNED** | Có trong Master Spec §5 (đề xuất của nhóm), Android chưa code |
| **PROPOSED** | Android cần nhưng không có trong Master Spec — cần Backend xem xét |
| **CONFLICT** | Android và Master Spec khác nhau (path/method/DTO/auth) |
| **Backend Verified** | **Source** = đối chiếu source + MockWebServer test · **Live** = đã gọi Backend đang chạy (chưa mục nào) · **No** = chưa có trên Backend |

---

## 1. Networking layer hiện tại

| Hạng mục | Hiện trạng | Bằng chứng |
|---|---|---|
| HTTP client | Retrofit 2.11 + Gson; OkHttp 3.14.9 (bản Retrofit kéo theo) | `network/ApiClient` |
| OkHttp config | Timeout connect 10s / read 20s / write 20s; **không** logging interceptor; không certificate pinning | `ApiClient.create` |
| Interceptor | `BasicAuthInterceptor`: gắn `Authorization: Basic` từ `CredentialStore` **chỉ** khi request cùng scheme+host+port với Backend; giữ nguyên header tường minh (lời gọi login) | `network/BasicAuthInterceptor` |
| Credentials | `CredentialStore` trong RAM (chỉ header đã mã hóa), lưu sau khi `/auth/me` thành công, xóa khi logout/401 | `network/CredentialStore` |
| Base URL | BuildConfig `API_BASE_URL`: debug `http://10.0.2.2:8080/` (ghi đè `-Psmartlib.debugApiUrl`), release `-Psmartlib.releaseApiUrl` bắt buộc `https://` (Gradle `require` + kiểm tra runtime). Path có tiền tố `api/v1/` trong `ApiService` | `app/build.gradle.kts`, `ApiConfig` |
| Cleartext | Chặn toàn app; bản **debug** mở cho `10.0.2.2`, `localhost`, `127.0.0.1` | `res/xml/network_security_config.xml` (main + `src/debug`) |
| Cờ module | `REMOTE_AUTH` (`smartlib.remoteAuth`, mặc định true), `REMOTE_STUDENTS` (`smartlib.remoteStudents`, mặc định true, cần REMOTE_AUTH); `USE_MOCK=true` cho các module còn lại | `ApiConfig`, `RepositoryProvider` |
| Envelope | `ApiEnvelope<T>{data, page{number,size,totalElements,totalPages}, error{code,message,requestId,fieldErrors[]}}` — khớp `common.api.ApiResponse` Backend | `network/ApiEnvelope` |
| Error parsing | `RemoteCalls`: luôn đọc error body; `Result.code` = `error.code` Backend (hoặc `HTTP_<status>` nếu body không phải envelope); `Result.httpStatus`; `Result.fieldErrors` (dịch thông điệp Bean Validation phổ biến); lỗi IO → `NETWORK`; 2xx thiếu `data` → `BAD_RESPONSE`; 401 ngoài login → xóa phiên | `repository/remote/RemoteCalls` |
| Request DTO | `CreateStudentRequest`, `UpdateStudentRequest` (+ cũ: `BookRequest`, `CopyRequest`, `BorrowRequest`, `MoneyRequest`, `PinRequest`). `LoginRequest` đã xóa (endpoint không tồn tại) | `network/dto/*` |
| Response DTO | `AccountResponse`, `StudentResponse` (các module cũ vẫn dùng model domain) | `network/dto/*` |
| Kết quả nghiệp vụ | `model/Result<T>{data, code, message, triesLeft, httpStatus, fieldErrors}`; thêm code `NETWORK`, `BAD_RESPONSE` | `model/Result` |
| Remote repositories | `RemoteAuthRepository`, `RemoteStudentRepository` (Phase 1), `RemoteBookRepository` (path cũ, tắt) | `repository/remote/*` |
| Mock services | 8 `Mock*Repository` → `demo/MockBackend` (giữ nguyên) | `repository/mock/*` |

---

## 2. API đã khai báo trong Android (`network/ApiService.java`)

| Module | Method | Endpoint (Android) | Request DTO | Response DTO | Screen | Auth | Implementation | Backend Verified |
|---|---|---|---|---|---|---|---|---|
| Auth | GET | `api/v1/auth/me` | header `Authorization: Basic` | `AccountResponse{id,username,role,status,studentId}` | LoginFragment | Basic (ADMIN, STUDENT) | **CODED (Retrofit)** — `RemoteAuthRepository.login` | **Source** |
| Student | GET | `api/v1/students/me` | — | `StudentResponse` | ProfileFragment (SV), login (họ tên) | Basic STUDENT | **CODED** — `RemoteStudentRepository.me`, `RemoteAuthRepository` | **Source** |
| Student | GET | `api/v1/students?keyword&classDepartment&hasAccount&page&size&sort` | — | `List<StudentResponse>` + `page` | PatronListFragment | Basic ADMIN | **CODED** — `search` (sort chỉ `studentCode|fullName|classDepartment|createdAt`) | **Source** |
| Student | GET | `api/v1/students/{id}` | — | `StudentResponse` | PatronDetailFragment, PatronFormFragment | Basic ADMIN | **CODED** — `get` | **Source** |
| Student | POST | `api/v1/students` | `CreateStudentRequest{studentCode,fullName,dateOfBirth?,classDepartment?,avatarUrl?}` | `StudentResponse` (201) | PatronFormFragment | Basic ADMIN | **CODED** — `create` | **Source** |
| Student | PATCH | `api/v1/students/{id}` | `UpdateStudentRequest{fullName?,dateOfBirth?,classDepartment?,avatarUrl?}` (null = giữ nguyên) | `StudentResponse` | PatronFormFragment | Basic ADMIN | **CODED** — `update` | **Source** |
| User | POST | `api/v1/users` | `{username,password,role:"STUDENT",studentId}` (`StudentAccountBody`, role cố định, one-shot) | `UserResponse{id,username,role,status,studentId,lastLoginAt,createdAt}` (201) | StudentAccountFragment | Basic ADMIN | **CODED + E2E 04/12 (M2C)** — `RemoteUserAccountRepository.createStudentAccount`; 409 `USERNAME_ALREADY_EXISTS`/`STUDENT_ALREADY_LINKED`, 400 `VALIDATION_FAILED`/`PASSWORD_TOO_LONG`, 404 `STUDENT_NOT_FOUND`, 422 role/profile | **Source** (`UserController`, `CreateUserRequest`, `UserService`) |
| Card session | GET | `api/v1/virtual-readers` | — | `List<VirtualReaderResponse{name,cardPresent,configured}>` | ReaderFragment (chọn đầu đọc) | Basic ADMIN | **CODED (M1)** — `RemoteCardSessionRepository.readers` | **Source + REST_API_CONTRACT_CURRENT §5** |
| Card session | POST | `api/v1/card-sessions` | `OpenCardSessionRequest{readerName?, cardId?}` (Android gửi `readerName`; chưa dùng `cardId`) | `CardSessionResponse{sessionId,readerName,connectionStatus,idleExpiresAt,status}` (201) | ReaderFragment (Insert) | Basic ADMIN | **CODED (M1)** — `open` | **Source + Contract** |
| Card session | GET | `api/v1/card-sessions/{sessionId}/status` | — | `ChipStatusResponse{cardUid,appletState,pinTriesLeft,pukTriesLeft,readAt,cardId,studentId}` | ReaderFragment (Đọc lại trạng thái) | Basic ADMIN (chỉ người mở) | **CODED (M1)** — `status` | **Source + Contract** |
| Card session | DELETE | `api/v1/card-sessions/{sessionId}` | header Authorization chụp lúc gọi | 204 không body | ReaderFragment (Eject), logout, huỷ Activity | Basic ADMIN (chỉ người mở) | **CODED (M1)** — `close` (401 ở đây không làm hết phiên đăng nhập) | **Source + Contract** |
| Card session | POST | `api/v1/card-sessions/{sessionId}/verify-pin` | `PinBody` `{"pin":"4–6 chữ số"}` (từ `char[]`, one-shot, xoá sau gửi) | `VerifyPinResponse{verified,cardUid,appletState,pinTriesLeft,verifiedAt}` | ReaderFragment (khối dữ liệu bảo vệ) | Basic ADMIN (chủ phiên) | **CODED (M2 DRAFT)** — `RemoteCardPinRepository.verifyPin`; lỗi 422 `CARD_PIN_INCORRECT` + `details.pinTriesLeft`, 409 `CARD_PIN_BLOCKED`/`CARD_NOT_ISSUED`/`CARD_DESTROYED`/`CARD_MISMATCH`, 404, 400, 403 | **Source `9c5f591` + Contract DRAFT** (MockWebServer) |
| Card session | GET | `api/v1/card-sessions/{sessionId}/profile` | — | `CardProfileResponse{cardUid,studentCode,fullName,birthDate?,classDepartment,expiryDate,source,readAt}` | ReaderFragment | Basic ADMIN (chủ phiên) | **CODED (M2 DRAFT)** — `profile`; 409 `CARD_PIN_NOT_VERIFIED` → nhập PIN lại; 502 `CARD_RESPONSE_INVALID` | **Source `9c5f591` + Contract DRAFT** (MockWebServer) |
| Card | POST | `api/v1/cards/issue` | `IssueBody` `{idempotencyKey,sessionId,studentId,pin,puk,expiresOn}` (char[] → JSON, one-shot, xoá sau gửi; không cardUid/policy) | `IssueCardResponse{operationId,operationStatus,cardId,cardUid,studentId,issuanceStatus,managementStatus,expiresOn,issuedAt,replayed,chip?}` (201 / 200 replay; không PUK) | RemoteIssueCardFragment | Basic ADMIN (phiên của mình) | **CODED (M2 v1.0)** — `RemoteCardIssueRepository.issue` + `IssueFlow`; lỗi theo §1.4 (`details.operationId/cardId/sw/failureReason`) | **Source `6ca55a2` + Contract APPROVED** (MockWebServer) |
| Card | POST | `api/v1/cards/operations/{operationId}/reconcile` | `ReconcileIssueRequest{sessionId}` (không `sameCardConfirmed`) | `IssueCardResponse` (`RECONCILED`) | RemoteIssueCardFragment (khi UNKNOWN) | Basic ADMIN | **CODED (M2 v1.0)** — `reconcile`; 409 `CARD_MISMATCH` + `details.observedState` → vẫn UNKNOWN; 422 `CARD_OPERATION_FAILED` → được phát hành lại (key/PUK mới) | **Source `6ca55a2` + Contract APPROVED** (MockWebServer) |
| Book | GET | `api/books?q=&category=` | — | `ApiEnvelope<List<Book>>` | ExploreFragment, BookListFragment | Không | **CODED (Retrofit)** khi `USE_MOCK=false` · CONFLICT path (`/api/v1/books`) | No |
| Book | GET | `api/books/{id}` | — | `ApiEnvelope<Book>` | BookDetailFragment, AdminBookDetailFragment | Không | **CODED** · CONFLICT path; `{id}` String vs PK số | No |
| Book | POST | `api/books` | `BookRequest{book,initialCopies}` | `ApiEnvelope<Book>` | BookFormFragment | Không | **CODED** · CONFLICT path/DTO (`initialCopies` không có trong spec) | No |
| Book | PUT | `api/books/{id}` | `BookRequest` | `ApiEnvelope<Book>` | BookFormFragment | Không | **CODED** · CONFLICT (spec: `PATCH /books/{id}`) | No |
| Copy | GET | `api/books/{id}/copies` | — | `ApiEnvelope<List<BookCopy>>` | CopyListFragment | Không | **CODED** · CONFLICT (spec: `GET /book-copies`) | No |
| Copy | GET | `api/copies/borrowable?q=` | — | `ApiEnvelope<List<BookCopy>>` | BorrowFragment (bước 2) | Không | **CODED** · không có trong spec → **PROPOSED** | No |
| Copy | POST | `api/books/{id}/copies` | `CopyRequest{copyId,shelf,status}` | `ApiEnvelope<BookCopy>` | CopyListFragment | Không | **CODED** · spec có `POST /books/{id}/copies` nhưng sửa là `PATCH /book-copies/{id}`; Android dùng chung POST cho tạo+sửa | No |
| Card | GET | `api/cards/{id}` | — | `ApiEnvelope<SmartCard>` | CardDetailFragment | Không | **DECLARED ONLY** · CONFLICT DTO (`SmartCard` chứa `pinHash/pukHash`, balance… ) | No |
| Card | POST | `api/cards/{id}/verify-pin` | `PinRequest{pin}` | `ApiEnvelope<String>` (pinToken) | PinSheet, wizards | Không | **DECLARED ONLY** · **CONFLICT** (spec: `POST /card-sessions/{sessionId}/verify-pin` → `{verified}`; không có pinToken) | No |
| Loan | POST | `api/circulation/borrow` | `BorrowRequest{cardId,copyId,pinToken}` | `ApiEnvelope<LibraryTransaction>` | BorrowFragment | Không | **DECLARED ONLY** · **CONFLICT** (spec: `POST /loans/borrow {sessionId,studentId,bookCopyId,idempotencyKey}`) | No |
| Wallet | POST | `api/wallet/top-up` | `MoneyRequest{cardId,amount,pinToken}` | `ApiEnvelope<LibraryTransaction>` | FinanceFragment | Không | **DECLARED ONLY** · CONFLICT (spec: `POST /wallet/topups`) | No |
| Wallet | POST | `api/wallet/pay-fine` | `MoneyRequest` | `ApiEnvelope<LibraryTransaction>` | FinanceFragment | Không | **DECLARED ONLY** · CONFLICT (spec: `POST /wallet/fine-payments`) | No |

**Tổng (M1, 03/12/2026):** 22 endpoint khai báo · **10** đã đối chiếu source/Contract Backend và được gọi khi cờ REMOTE_* bật (6 Auth/Student + 4 Card Session) · 7 Book/Copy chỉ gọi khi `USE_MOCK=false` (Backend chưa có) · 5 chỉ khai báo · **0 đã gọi thử Backend đang chạy** (Backend không khởi động được trên máy dev — MySQL từ chối đăng nhập).

> Nguồn hợp đồng chính thức hiện tại: `C:UsersAcerIdeaProjectsSmartLibrarydocscontractsREST_API_CONTRACT_CURRENT.md` (Backend, 03/12/2026).

### 2.1 Endpoint Backend đã có nhưng Android chưa dùng (đọc từ source Backend)

> Backend có **16** endpoint (REST_API_CONTRACT_CURRENT). Android đã code 10; còn 6 dưới đây.

| Endpoint | Quyền | Ghi chú |
|---|---|---|
| `POST /api/v1/users` | ADMIN | **Đã dùng (M2C)** — chỉ cấp tài khoản STUDENT (A05); Android không tạo ADMIN |
| `PATCH /api/v1/users/{id}/status` | ADMIN | Khóa/mở tài khoản (A04, Phase 2) |
| `GET /api/v1/cards` | ADMIN | Lọc `studentId, cardUid, managementStatus, issuanceStatus` |
| `GET /api/v1/cards/{id}` | ADMIN, STUDENT (chủ thẻ) | Metadata thẻ |
| `GET /api/v1/students/{studentId}/cards` | ADMIN, STUDENT (chủ) | Thẻ của SV (kể cả lịch sử) |
| `GET /api/v1/cards/{id}/operations` | ADMIN, STUDENT (chủ) | Lịch sử thao tác thẻ |

---

## 3. Thao tác repository chỉ có MOCK (chưa có endpoint Android) → đối chiếu target

| Module | Repository method (Android) | Target endpoint (Master Spec §5) | Screen | Auth (target) | Implementation | Backend Verified |
|---|---|---|---|---|---|---|
| Auth | `AuthRepository.login` | `GET /auth/me` (Basic) | LoginFragment | Basic | MOCK · CONFLICT (role do client chọn) | No |
| Auth | `AuthRepository.logout` | — (xóa credential phía client) | ProfileFragment, AdminMoreFragment | — | MOCK (cục bộ, đúng hướng) | n/a |
| Student | `ReaderRepository.list` | `GET /students` | PatronListFragment, IssueCardFragment b1 | ADMIN | MOCK → PLANNED | No |
| Student | `ReaderRepository.get` | `GET /students/{id}` · SV: `GET /students/me` | PatronDetailFragment, ProfileFragment | ADMIN / STUDENT | MOCK → PLANNED (SV hiện lấy theo `readerId` client giữ — cần `/me`) | No |
| Student | `ReaderRepository.save` | `POST /students` · `PATCH /students/{id}` | PatronFormFragment | ADMIN | MOCK → PLANNED | No |
| User | `UserAccountRepository.createStudentAccount` | `POST /users` (STUDENT) · `PATCH /users/{id}/status`, `GET /users` chưa dùng (Backend chưa có `GET /users`) | StudentAccountFragment (A05) | ADMIN | `POST` REAL (E2E M2C) · status: NOT FOUND | Yes (POST) |
| Card | `CardRepository.list` | `GET /cards` | CardListFragment, CardPicker | ADMIN | MOCK → PLANNED | No |
| Card | `CardRepository.get` | `GET /cards/{cardId}` | CardDetailFragment, wizards | ADMIN/owner | MOCK → PLANNED | No |
| Card | `CardRepository.ofReader` | `GET /students/{id}/cards` · SV: PROPOSED `GET /students/me/card(s)` | MyCardFragment, StudentHome | ADMIN / STUDENT | MOCK → PLANNED/PROPOSED | No |
| Card session | `CardRepository.readInserted` | `POST /card-sessions` + `GET /card-sessions/{id}/status` | ReaderFragment (`ReaderDeviceViewModel.insert`) | ADMIN | Remote: **CODED (M1)** qua `CardSessionRepository`; `readInserted` chỉ còn ở Chế độ Demo | No (chưa chạy Backend) |
| Card session | `ReaderDeviceViewModel.eject` | `DELETE /card-sessions/{id}` | ReaderFragment | ADMIN | Remote: **CODED (M1)**; Demo: cục bộ | No (chưa chạy Backend) |
| Card session | `CardRepository.verifyPin` | `POST /card-sessions/{id}/verify-pin` | PinSheet, 6 wizard | ADMIN | MOCK · CONFLICT (pinToken vs session) | No |
| Card session | `CardRepository.readProtected` | `GET /card-sessions/{id}/profile` + `/borrowed` + `/history` + `/balance` | ReaderFragment, CardDetailFragment | ADMIN | MOCK · CONFLICT (1 lời gọi gộp vs 4 endpoint; 3 lệnh Applet chưa có) | No |
| Card | `CardRepository.issue` | `POST /cards/issue` | IssueCardFragment | ADMIN | MOCK · CONFLICT DTO (thiếu sessionId, cardUid, policy, idempotencyKey, expiresOn) | No |
| Card session | `CardPinChangeRepository.changePin` (Remote: `RemoteCardPinRepository`) · Demo: `CardRepository.changePin` | `POST /card-sessions/{id}/change-pin` `{oldPin,newPin}` → `ChangePinResponse` | RemoteChangePinFragment (ADMIN, từ Đầu đọc) · Demo: ChangePinFragment | ADMIN, chủ phiên | **CODED + MOCK TESTED (M3-PIN-D1)** — Backend `993c3bf`; chưa chạy Backend thật (DEV đang chạy bản cũ). Mã lỗi mới: `CARD_NOT_REGISTERED`, `CARD_NOT_ACTIVE`, `CARD_PIN_CHANGE_UNKNOWN` | Yes (Remote) |
| Card session | `CardRepository.verifyPuk` | — (spec không tách bước verify PUK) | PukFragment b1 | ADMIN | MOCK · CONFLICT (Applet không có lệnh verify PUK riêng) | No |
| Card session | `CardDataRepository.unblock` (Remote: `RemoteCardDataRepository`) · Demo: `CardRepository.unblock` | `POST /card-sessions/{id}/unblock` `{puk,newPin}` → `CardWriteResponse` | RemoteUnblockFragment · Demo: PukFragment | ADMIN | **CODED + MOCK TESTED (M3 FINAL)** — đã đồng bộ `REST_API_CONTRACT_M3.md` v1.0 (Backend m3-final @ 4b93eb8); chưa chạy Backend thật. Lỗi đề xuất: 422 `CARD_PUK_INCORRECT` (`details.pukTriesLeft`), `CARD_UNBLOCK_UNKNOWN` | Yes (Remote) |
| Card | `CardRepository.renew` | `POST /card-sessions/{id}/renew` (spec §5.3) — **lưu ý:** prompt onboarding liệt kê `POST /cards/{id}/renew` | RenewFragment | ADMIN | MOCK · **CONFLICT nội bộ tài liệu** cần chốt | No |
| Card | `CardRepository.revoke` | `POST /cards/{cardId}/revoke` | CardDetailFragment | ADMIN | MOCK → PLANNED | No |
| Card session | `CardDataRepository.updateProfile` · Demo: `CardRepository.updateProfile` | `PATCH /card-sessions/{id}/profile` `{fullName,dateOfBirth,classDepartment}` → `CardWriteResponse` (có thể kèm hồ sơ) | RemoteCardProfileFragment · Demo: CardEditFragment | ADMIN + phiên PIN | **CODED + MOCK TESTED (M3 FINAL)** — đã đồng bộ `REST_API_CONTRACT_M3.md` v1.0 (Backend m3-final @ 4b93eb8); chưa chạy Backend thật. Lỗi: 422 `CARD_PROFILE_NOT_ENCODABLE`, `CARD_PROFILE_UPDATE_UNKNOWN` | Yes (Remote) |
| Card session | `CardDataRepository.writePhoto` · Demo: `CardRepository.updatePhoto` | `PUT /card-sessions/{id}/photo` body `image/jpeg` (1..3072 B) → `CardWriteResponse{photoBytes,blocks}` | RemoteCardPhotoFragment · Demo: CardEditFragment | ADMIN + phiên PIN | **CODED + MOCK TESTED (M3 FINAL)** — đã đồng bộ `REST_API_CONTRACT_M3.md` v1.0 (Backend m3-final @ 4b93eb8); chưa chạy Backend thật. Lỗi: `CARD_PHOTO_INCOMPLETE`, `CARD_PHOTO_TOO_LARGE`, `CARD_PHOTO_INVALID`, `CARD_PHOTO_WRITE_UNKNOWN` | Yes (Remote) |
| Card session | `CardDataRepository.readPhoto` | `GET /card-sessions/{id}/photo` → `image/jpeg` thô **hoặc** JSON `data.imageBase64` | RemoteCardPhotoFragment | ADMIN + phiên PIN | **CODED + MOCK TESTED (M3 FINAL)** — đã đồng bộ `REST_API_CONTRACT_M3.md` v1.0 (Backend m3-final @ 4b93eb8); chưa chạy Backend thật. 404 `CARD_PHOTO_NOT_FOUND` → chip chưa có ảnh | Yes (Remote) |
| Card | — | `GET /cards/{cardId}/operations` | Không có màn riêng | ADMIN | NOT FOUND | No |
| Card | — | `GET /virtual-readers` | ReaderFragment | ADMIN | **CODED (M1)** | No (chưa chạy Backend) |
| Book | `BookRepository.*` | `GET/POST /books`, `PATCH /books/{id}`, `GET /book-copies`, `POST /books/{id}/copies`, `PATCH /book-copies/{id}` | Book*, CopyList | AUTH/ADMIN | CODED (Retrofit, path cũ) + MOCK | No |
| Loan | `LoanRepository.activeLoans` | `GET /loans` | ActiveLoansFragment | ADMIN | MOCK → PLANNED | No |
| Loan | `LoanRepository.loansOfReader` | `GET /students/me/loans` (SV) | MyLoans, LoanHistory, StudentHome | STUDENT | MOCK → PLANNED | No |
| Loan | `LoanRepository.loansOfCard` | PROPOSED `GET /loans?cardId=` | ReturnFragment b2, CardDetail | ADMIN | MOCK → PROPOSED | No |
| Loan | `LoanRepository.get` | `GET /loans/{loanId}` | LoanDetailFragment | ADMIN/owner | MOCK → PLANNED | No |
| Loan | `LoanRepository.eligibility` | `POST /loans/precheck` | BorrowFragment b3 | ADMIN | MOCK → PLANNED | No |
| Loan | `LoanRepository.borrow` | `POST /loans/borrow` | BorrowFragment | ADMIN | MOCK · CONFLICT (xem §2) | No |
| Loan | `LoanRepository.quoteReturn` | PROPOSED `GET /loans/{id}/return-quote` | ReturnFragment b3–4 | ADMIN | MOCK → PROPOSED | No |
| Loan | `LoanRepository.returnBook` | `POST /loans/{loanId}/return` | ReturnFragment | ADMIN | MOCK → PLANNED | No |
| Wallet | — | `GET /students/me/wallet` | WalletFragment (đang lấy từ thẻ mock) | STUDENT | MOCK → PLANNED | No |
| Wallet | `WalletRepository.topUp` | `POST /wallet/topups` | FinanceFragment | ADMIN | MOCK · CONFLICT path | No |
| Wallet | `WalletRepository.payFine` | `POST /wallet/fine-payments` | FinanceFragment | ADMIN | MOCK · CONFLICT path | No |
| Transaction | `TransactionRepository.journal` | `GET /transactions` · SV: `GET /students/me/transactions` | TxListFragment, WalletFragment | ADMIN / STUDENT | MOCK → PLANNED | No |
| Transaction | `TransactionRepository.get` | `GET /transactions/{id}` | TxDetailFragment | ADMIN/owner | MOCK → PLANNED | No |
| Dashboard | `TransactionRepository.stats` | PROPOSED `GET /dashboard/stats` | AdminHome, FinOverview | ADMIN | MOCK → PROPOSED | No |
| Notice | `TransactionRepository.notices/markNoticesRead` | PROPOSED `GET /notices`, `POST /notices/read` | NotificationsFragment, AdminHome | ADMIN | MOCK → PROPOSED | No |
| Recon | `ReconciliationRepository.list/get` | `GET /reconciliation/issues` (+ PROPOSED `/{id}`) | ReconList, ReconDetail | ADMIN | MOCK → PLANNED | No |
| Recon | `ReconciliationRepository.recheck` | `POST /reconciliation/cards/{cardId}/check` | ReconDetailFragment | ADMIN | MOCK · CONFLICT (Android theo issueId, spec theo cardId) | No |
| Recon | `ReconciliationRepository.escalate` | `POST /reconciliation/issues/{id}/resolve` (gần nhất) | ReconDetailFragment | ADMIN | MOCK · CONFLICT ngữ nghĩa (escalate ≠ resolve) | No |

---

## 4. Authentication contract

| Mục | Backend thật (SecurityConfig) | Android Phase 1 | Trạng thái |
|---|---|---|---|
| Cơ chế | HTTP Basic stateless, BCrypt, không session/cookie, CSRF tắt | `BasicAuthInterceptor` gắn header cho mọi request tới Backend | **IMPLEMENTED — UNVERIFIED REAL BACKEND** |
| Login | `GET /api/v1/auth/me` | `RemoteAuthRepository.login` (header tường minh, lưu credentials chỉ khi 200) | Khớp |
| Role | Từ response (`ADMIN`/`STUDENT`) | `Role.fromBackend`: `STUDENT`→`Role.USER`; giá trị khác → từ chối; Login Remote không có chọn vai trò | Khớp |
| Trạng thái tài khoản | LOCKED/DISABLED → 401 `ACCOUNT_LOCKED`/`ACCOUNT_DISABLED` (chỉ sau khi mật khẩu đúng) | Thông điệp riêng; thêm kiểm tra phòng thủ `status != ACTIVE` trong body | Khớp |
| Lưu credential | — | Chỉ RAM (`CredentialStore`); không SharedPreferences/Keystore → tắt app phải đăng nhập lại | An toàn; "ghi nhớ đăng nhập" chưa làm |
| Logout | Không có endpoint | `logout()` xóa `CredentialStore` + `SessionManager`; test xác nhận request sau logout không có `Authorization` | Khớp |
| 401 giữa phiên | Basic xác thực lại mỗi request (khóa có hiệu lực ngay) | `RemoteCalls` → `RepositoryProvider.onSessionRejected` → `SessionManager.expire()` → `MainActivity` về Login + snackbar | IMPLEMENTED — UNVERIFIED |
| Quyền | `/students/me` chỉ STUDENT; `/students/**` khác chỉ ADMIN; 403 `ACCESS_DENIED` | 403 → thông báo không có quyền, không xóa phiên | Khớp |
| JWT | Không | Không | OK |

---

## 5. Contract Conflicts (cần nhóm chốt trước khi tích hợp)

| ID | Chủ đề | Android hiện tại | Master Spec / prompt | Đề xuất hướng xử lý |
|---|---|---|---|---|
| CC-M2-01 | Hợp đồng M2 (ISSUE_CARD, reconcile, VERIFY_PIN, GET_INFO) | **ĐÃ GIẢI QUYẾT (03/12):** code theo `REST_API_CONTRACT_M2_APPROVED.md` v1.0 (FROZEN), đối chiếu source `6ca55a2`. VERIFY_PIN/GET_INFO, HTTP status, ErrorCode, `error.details` không đổi so với DRAFT (diff 9c5f591→6ca55a2: chỉ bỏ `RECONCILIATION_CONFIRMATION_REQUIRED`) | — | Theo Change Control (Master Spec v1.1 §13) nếu có bản mới |
| CC-M2-02 | Nguồn PUK khi phát hành | **ĐÃ GIẢI QUYẾT (M2-D2/D3):** Remote: Android (ADMIN) sinh PUK 8 số `SecureRandom`, hiển thị cho thủ thư lưu TRƯỚC khi gửi, gửi trong request; response không có PUK. Demo giữ luồng mock | — | Không lưu/log PUK; retry dùng lại PUK cũ, không sinh mới khi chưa có kết quả cuối |
| CC-01 | Base path | `api/...` | `/api/v1/...` | ✅ **Đã xử lý (Phase 1)** cho Auth/Student; Book/Card/Loan/Wallet vẫn path cũ cho tới khi Backend có |
| CC-02 | Login | `POST api/auth/login` + body | `GET /auth/me` + Basic | ✅ **Đã xử lý (Phase 1)** — xóa `login`/`LoginRequest` |
| CC-03 | Role | client chọn; enum `USER` | server trả; enum `STUDENT` | ✅ **Đã xử lý (Phase 1)** — `Role.fromBackend`; chọn vai trò chỉ còn ở Chế độ Demo |
| CC-04 | Envelope | `{success,data,code,message}` | Backend thật: `{data, page?}` / `{error:{code,message,requestId,fieldErrors?}}` + HTTP status thật | ✅ **Đã xử lý (Phase 1)** — `ApiEnvelope` + `RemoteCalls` |
| CC-05 | Xác thực PIN | `cards/{id}/verify-pin` → pinToken dùng 1 lần | `card-sessions/{sessionId}/verify-pin` → `{verified}`; phiên PIN nằm trên Applet | Chuyển sang mô hình card-session; bỏ pinToken khỏi DTO |
| CC-06 | Phiên đầu đọc | **Đã xử lý ở Remote (M1)**: `CardSessionLifecycle` giữ `sessionId`; Demo vẫn client-only | `POST/GET/DELETE /card-sessions`; body `{readerName?, cardId?}` (Spec ghi `{cardId, readerKey}`) | Theo Backend. Còn lại: các lệnh thẻ sau (verify-pin, profile…) phải dùng `sessionId` |
| CC-07 | GET_STATUS | **Đã xử lý ở Remote (M1)**: `ChipStatusResponse` → `model/ChipStatus`; Demo vẫn `SmartCard` | `{cardUid, appletState, pinTriesLeft, pukTriesLeft, readAt, cardId, studentId}` (cardId/studentId MySQL, không có tên/MSSV) | Tên/MSSV: cần gọi thêm `GET /students/{studentId}` (chưa làm — tránh request thừa khi đang giữ reader) |
| CC-08 | Dữ liệu bảo vệ | 1 call `readProtected` | 4–5 endpoint riêng (profile/photo/borrowed/history/balance) | Repository gọi tuần tự hoặc Backend thêm endpoint gộp |
| CC-09 | Mượn sách | `circulation/borrow {cardId,copyId,pinToken}` | `/loans/borrow {sessionId,studentId,bookCopyId,idempotencyKey}` | Theo spec |
| CC-10 | Nạp/phạt | `wallet/top-up`, `wallet/pay-fine` | `wallet/topups`, `wallet/fine-payments` | Theo spec |
| CC-11 | Gia hạn | `renew(cardId, puk, newExpiry)` | spec §5.3: `POST /card-sessions/{id}/renew`; prompt onboarding: `POST /cards/{id}/renew` | **Tài liệu tự mâu thuẫn — cần chốt** (RENEW_CARD là APDU nên cần session) |
| CC-12 | Mở khóa PUK | 2 bước: `verifyPuk` rồi `unblock` | 1 lệnh `UNBLOCK(PUK + PIN mới)` | Gộp thành 1 bước ở UI (nhập PUK + PIN mới rồi gửi) |
| CC-13 | Ảnh thẻ | gửi URI cục bộ + số byte | `PUT .../photo` JPEG ≤ 3072B | Gửi bytes (multipart/base64 — chưa chốt) |
| CC-14 | ID | String (`"c1"`, `"BC-…"`), `cardNo` hiển thị | PK số; `cardUid` 16 hex; `copyCode` 16 hex | Cập nhật model/DTO |
| CC-15 | Trạng thái thẻ | `CardStatus{UNISSUED,ACTIVE,PIN_BLOCKED,EXPIRED,REVOKED,CANCELLED}` | 3 trường riêng: `applet_state`, `management_status`, `issuance_status` (+ `expires_on`) | Tách model, không gộp |
| CC-16 | Loại giao dịch | `TxType` gồm `TOP_UP`, `RENEW`, `ISSUE`, `CHANGE_PIN`, `UNBLOCK`, `PROFILE`, `PHOTO`, `REVOKE`; mock tăng counter cho CHANGE_PIN/UNBLOCK/PROFILE/PHOTO | `transaction_type = BORROW|RETURN|TOPUP|PAY_FINE|RENEW_CARD`; `operation_type` riêng; counter chỉ cho lệnh có receipt | Tách "operation" và "transaction"; sửa mock |
| CC-17 | Phát hành | `issue(cardId, readerId, pin, puk, years, photoUri)` | `{studentId, sessionId, cardUid, initialPin, initialPuk, expiresOn, policy, idempotencyKey}` | Theo spec; nguồn CardID chưa chốt (OD-07) |
| CC-18 | Đối soát | recheck/escalate theo issueId | check theo cardId, resolve theo issueId | Chốt |
| CC-19 | Idempotency | không có | `X-Idempotency-Key`/`idempotencyKey` bắt buộc cho lệnh ghi | Sinh UUID mỗi thao tác ghi ở ViewModel, giữ khi retry thủ công |
| CC-20 | Hồ sơ trên thẻ | name, faculty, cohort | name(48B), dateOfBirth, classDepartment(32B) | Theo spec |
| CC-21 | Hồ sơ SV (MySQL) | Demo: email, phone, faculty, cohort, MSSV 8 số | Backend: `studentCode` 4–12 chữ/số (Backend tự viết hoa), `fullName`, `dateOfBirth`, `classDepartment`, `avatarUrl`, `userId` | ✅ Remote dùng trường Backend; Demo giữ form cũ |
| CC-22 | Xóa giá trị qua PATCH | — | PATCH: null = giữ nguyên → không có cách xóa `dateOfBirth/classDepartment/avatarUrl` | **Cần Backend xác nhận**; Android hiện chặn xóa và báo lỗi tại trường |
| CC-23 | Số endpoint | prompt: 13 API | source Backend: 16 mapping | **Cần Backend xác nhận** danh sách chính thức |

---

## 6. HTTP & business error handling

Theo Master Spec §4.2–4.3 (đề xuất, chưa chốt). Cột "Android hiện tại" dựa trên code.

| HTTP | Ý nghĩa (spec) | Android cần làm | Android hiện tại |
|---|---|---|---|
| 400 | `VALIDATION_FAILED` (+fieldErrors), `MALFORMED_REQUEST`, `INVALID_SORT` | Hiển thị lỗi theo trường | ✅ fieldErrors → `TextInputLayout.setError` (PatronForm) |
| 401 | Chưa xác thực / Basic sai / tài khoản khóa | Xóa credential, về Login, báo lỗi | ✅ Login: `INVALID_CREDENTIALS/ACCOUNT_LOCKED/ACCOUNT_DISABLED`; giữa phiên: xóa credential + về Login |
| 403 | Đã xác thực nhưng không đủ quyền | Thông báo không có quyền, không retry | ✅ `ACCESS_DENIED` → thông điệp, giữ phiên |
| 404 | Không tìm thấy / không lộ dữ liệu người khác | Empty/error state | ✅ `STUDENT_NOT_FOUND`, `STUDENT_PROFILE_NOT_FOUND` → error state |
| 409 | Conflict (trùng, tồn kho, trạng thái) | Thông báo, tải lại dữ liệu | ✅ `STUDENT_CODE_ALREADY_EXISTS` → lỗi tại trường MSSV; `DATA_CONFLICT` → thông điệp |
| 422 | Validation nghiệp vụ | Hiển thị theo field/message | ✅ thông điệp chung kèm `error.message` (Student API hiện không trả 422) |
| 500 | Lỗi server | Thông báo chung, không stacktrace | ✅ thông điệp chung kèm `requestId` |
| — | Không kết nối được | Báo mất kết nối | ✅ `Result.NETWORK` |
| 503/504 | Simulator/gateway không sẵn sàng, timeout | Với lệnh ghi → coi là **UNKNOWN**, không retry | `NO_RESPONSE` (đầu đọc), `UNKNOWN_RESULT` mock |

**Mã lỗi Backend THẬT (`exception/ErrorCode`) — Android dùng nguyên `error.code` làm `Result.code`:** `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `INVALID_SORT`, `RESOURCE_NOT_FOUND`, `METHOD_NOT_ALLOWED`, `DATA_CONFLICT`, `INTERNAL_ERROR`, `AUTHENTICATION_REQUIRED`, `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED`, `ACCOUNT_DISABLED`, `ACCESS_DENIED`, `USER_NOT_FOUND`, `USERNAME_ALREADY_EXISTS`, `PASSWORD_TOO_LONG`, `STUDENT_ACCOUNT_REQUIRES_PROFILE`, `ADMIN_ACCOUNT_CANNOT_HAVE_PROFILE`, `CANNOT_CHANGE_OWN_STATUS`, `STUDENT_NOT_FOUND`, `STUDENT_PROFILE_NOT_FOUND`, `STUDENT_CODE_ALREADY_EXISTS`, `STUDENT_ALREADY_LINKED`, `CARD_NOT_FOUND`, `CARD_READER_*`, `CARD_SESSION_NOT_FOUND`, `CARD_MISMATCH`, `CARD_NOT_PRESENT`, `CARD_TIMEOUT` (504), `CARD_COMMUNICATION_FAILED`/`CARD_APPLET_NOT_FOUND`/`CARD_COMMAND_REJECTED`/`CARD_RESPONSE_INVALID` (502). Thông điệp tiếng Việt có sẵn cho nhóm Auth/Student trong `RemoteCalls.message`.

**Mã lỗi nghiệp vụ đề xuất (Master Spec §4.3) ↔ Android `Result` code (mock) — vẫn áp dụng cho các module chưa tích hợp:**

| Spec code | Android code tương ứng | Ghi chú |
|---|---|---|
| `AUTH_INVALID_CREDENTIALS` | `LOGIN` | |
| `AUTH_ACCOUNT_DISABLED` | — | Thiếu |
| `FORBIDDEN` | — | Thiếu |
| `STUDENT_NOT_FOUND`, `CARD_NOT_FOUND` | `NOT_FOUND` | |
| `STUDENT_CODE_EXISTS` | — | Thiếu |
| `CARD_REVOKED`, `CARD_NOT_ISSUED` | `CARD_STATE` | Gộp |
| `CARD_INSTANCE_UNAVAILABLE` | `NO_RESPONSE` | |
| `CARD_PIN_NOT_VERIFIED` (SW 6982) | `AUTH_REQUIRED` | |
| `CARD_PIN_BLOCKED` (6983) | `PIN_BLOCKED` | |
| `CARD_PUK_BLOCKED` | `CARD_CANCELLED` | DESTROYED |
| (63Cx PIN/PUK sai) | `WRONG_PIN` / `WRONG_PUK` + `triesLeft` | Spec chưa đặt tên code |
| `CARD_EXPIRED` (6901) | — (chỉ trong eligibility) | Thiếu code riêng |
| `CARD_OPERATION_UNKNOWN` | `UNKNOWN_RESULT` | |
| `CARD_APDU_INVALID` | — | Thiếu |
| `BOOK_COPY_UNAVAILABLE`, `LOAN_LIMIT_REACHED`, `DEBT_LIMIT_EXCEEDED` (6902–6905) | `NOT_ELIGIBLE` | Gộp |
| `INVENTORY_CONFLICT` | — | Thiếu |
| `RECONCILIATION_REQUIRED` | — | Thiếu |
| (validation) | `INVALID` | |

Ánh xạ trạng thái giao dịch được prompt onboarding yêu cầu: `SUCCESS` → `Result.ok`; `BUSINESS_ERROR` → `INVALID/NOT_ELIGIBLE/CARD_STATE`; `AUTHENTICATION_ERROR` → `WRONG_PIN/WRONG_PUK/AUTH_REQUIRED`; `CARD_BLOCKED` → `PIN_BLOCKED/CARD_CANCELLED`; `CARD_EXPIRED` → **chưa có code riêng**; `CONNECTION_ERROR` → `NO_RESPONSE`/`NETWORK`; `OPERATION_UNKNOWN` → `UNKNOWN_RESULT`.

---

## 7. Quy tắc khi sửa networking

1. Đọc §5 Contract Conflicts; không tự đổi endpoint/DTO khi chưa có xác nhận Backend.
2. Endpoint mới chỉ khai báo trong `network/ApiService` + DTO trong `network/dto`.
3. Mỗi module có `Remote*Repository` theo khuôn `RemoteStudentRepository` (dùng `RemoteCalls`); `RepositoryProvider` chọn theo cờ module (`REMOTE_AUTH`, `REMOTE_STUDENTS`, sau này thêm cờ mới) — không bật `USE_MOCK=false` toàn cục khi module khác chưa có Remote.
3b. Viết Mock HTTP test (MockWebServer) với JSON lấy từ Backend thật; không đánh dấu Live khi chỉ test MockWebServer.
4. Không log body chứa password/PIN/PUK. Hiện **không** có `HttpLoggingInterceptor`; nếu thêm, chỉ ở debug và phải redact `Authorization`.
5. Cập nhật bảng ở tài liệu này + `ANDROID_IMPLEMENTATION_STATUS.md` sau mỗi thay đổi.
