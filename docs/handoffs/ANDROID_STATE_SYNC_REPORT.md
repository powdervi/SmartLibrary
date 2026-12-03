# ANDROID STATE SYNC REPORT — SMART LIBRARY

> **Ngày lập:** 03/12/2026 · **Người lập:** Android Agent · **Loại:** audit + bàn giao, **không sửa source**.
> **Nguồn đã đọc:** `AGENTS.md`, `SMART_LIBRARY_MASTER_SPEC_v1_0.md`, 6 file `docs/ANDROID_*.md`, `APDU_CONTRACT_SmartLibrary_v1.0.md` (thư mục Downloads — **chưa có trong repo**), source Android hiện tại, source + tài liệu Backend `C:\Users\Acer\IdeaProjects\SmartLibrary` (chỉ đọc: `BACKEND_IMPLEMENTATION_STATUS.md` và `CARD_GATEWAY_INTEGRATION_PLAN.md` cập nhật 03/12 10:12, controllers, DTO, `ErrorCode`, `SecurityConfig`).
> **Quy ước nhãn:** `UI_ONLY` · `MOCK` · `IMPLEMENTED_UNVERIFIED` (code thật, chưa có test tự động) · `UNIT_TESTED` (có unit/Mock HTTP test bằng MockWebServer — **không phải** Backend thật) · `BACKEND_INTEGRATED` (đã gọi Backend đang chạy) · `END_TO_END_VERIFIED` · `BLOCKED` · `NOT_IMPLEMENTED`.
> **Không có mục nào của Android đạt `BACKEND_INTEGRATED` hoặc `END_TO_END_VERIFIED`.**

---

## 1. Executive Summary

- **Đã code thật (Phase 1, 03/12/2026):**
  - Đăng nhập HTTP Basic (`GET /api/v1/auth/me`) và điều hướng theo role do Backend trả.
  - Hồ sơ sinh viên (`GET /api/v1/students/me`).
  - Quản lý sinh viên cho ADMIN (`GET/POST /api/v1/students`, `GET/PATCH /api/v1/students/{id}`).
  - Envelope `{data,page,error}` và xử lý lỗi 400/401/403/404/409/422/5xx/mạng.
  - Credentials chỉ giữ trong RAM; cleartext chỉ mở ở bản debug.
  - Trạng thái: **UNIT_TESTED** — 39/39 test pass, trong đó 31 test Mock HTTP dùng JSON đúng cấu trúc Backend.
- **Chưa gọi Backend thật lần nào:** Backend không chạy trên máy (`localhost:8080` không phản hồi, kiểm lại lúc lập báo cáo); emulator `emulator-5554` ở trạng thái `offline`.
- **Vẫn mock:** 32/40 destination — toàn bộ Thẻ/Card Reader, Phát hành/PIN/PUK/Gia hạn, Mượn/Trả, Ví, Sách, Giao dịch, Đối soát. Các màn này có banner "CHẾ ĐỘ MÔ PHỎNG".
- **Thay đổi lớn phía Backend sau Phase 1 (theo tài liệu Backend 03/12):** `card-sessions` + `virtual-readers` đã chạy **với Java Card Simulator thật** (SELECT + GET_STATUS, 8/8 test REST). Android **chưa** tích hợp card-session; đây là việc có thể bắt đầu ngay.
- **Rủi ro cao nhất:** toàn bộ Phase 1 và đợt đồng bộ UI **chưa commit**. Repo chỉ có 1 commit `b102336`; working tree có 45 file sửa, 1 file xóa và 26 mục mới chưa track.

---

## 2. Source Version & Git Status

| Mục | Giá trị |
|---|---|
| Nhánh | `main` (chưa có nhánh tính năng) |
| HEAD | `b102336 Initial commit: Smart Library Android prototype` — **commit duy nhất** |
| Remote | `https://github.com/powdervi/SmartLibrary` |
| Staged | `A SMART_LIBRARY_MASTER_SPEC_v1_0.md` (do người dùng stage) |
| Tracked đã sửa | **45 file** `M` + **1 file** `D` (`network/dto/LoginRequest.java`). `git diff --stat`: 46 files, +1714 / −258 |
| Untracked (26 mục) | Toàn bộ class Phase 1 (`network/CredentialStore`, `BasicAuthInterceptor`, `dto/{Account,Student}Response`, `dto/{Create,Update}StudentRequest`, `repository/remote/{RemoteCalls,RemoteAuthRepository,RemoteStudentRepository}`, `model/{Page,StudentQuery}`); `res/xml/network_security_config.xml`; `app/src/debug/`; các thư mục test mới; file của đợt đồng bộ UI (`model/CardProtectedData`, `utils/PhotoCompressor`, `viewmodel/PhotoViewModel`, 4 drawable); `docs/`; `AGENTS.md`; `ANDROID_FUNCTIONAL_AUDIT.md` |
| Thay đổi kể từ 02/12 | (a) Đồng bộ UI 02/12 (chưa commit): Card Reader UI, CardDetail/CardEdit/Renew/Borrow/MyCard, PhotoCompressor… (b) Phase 1 03/12: Auth + Students REST, cờ Gradle, network security, 33 test mới |
| Thay đổi sau báo cáo Phase 1 | Chỉ `AGENTS.md` (tài liệu). Không có source mới |

**Nguy cơ mất code: CAO.**
- File untracked sẽ mất nếu chạy `git clean`.
- Mọi thay đổi sẽ mất nếu `git checkout .`, `reset --hard`, hoặc thư mục bị hỏng.

**Khuyến nghị (cần người dùng cho phép):**
1. Tạo nhánh `feature/phase1-backend-auth-students`.
2. Commit tách hai phần: đồng bộ UI 02/12 và Phase 1 03/12.
3. Push lên remote.

---

## 3. Current Architecture

### 3.1 CURRENT IMPLEMENTATION

| Thành phần | Thực tế trong code |
|---|---|
| Ngôn ngữ/UI | Java 11 + XML + ViewBinding (147 file Java, 37 layout). Không Kotlin/Compose |
| Mẫu | Single Activity `MainActivity` + Navigation Component (`nav_graph.xml`, 40 destination) + MVVM (Fragment → ViewModel/LiveData → Repository interface) |
| Package | `ui/{auth,student,admin,common,components}`; `viewmodel/` (13); `repository/` (8 interface) + `repository/mock/` (8 + `MockExecutor`) + `repository/remote/` (`RemoteAuthRepository`, `RemoteStudentRepository`, `RemoteBookRepository`, `RemoteCalls`); `network/` (+`dto/`); `model/`; `demo/`; `navigation/RoleGuard`; `utils/` |
| Chọn Mock/Remote | `RepositoryProvider` chọn theo **module**. Cờ `ApiConfig.REMOTE_AUTH` / `REMOTE_STUDENTS` lấy từ `BuildConfig`, đặt qua Gradle property `smartlib.remoteAuth` / `smartlib.remoteStudents` (mặc định `true`). `ApiConfig.USE_MOCK = true` cho các module còn lại. `RepositoryProvider.demoReaders()` giữ bạn đọc mock cho luồng phát hành thẻ mô phỏng |
| Networking | Retrofit 2.11 + Gson + OkHttp 3.14.9. Timeout 10/20/20s. `BasicAuthInterceptor` chỉ gắn header khi cùng scheme+host+port Backend. Không có logging interceptor |
| Base URL | `BuildConfig.API_BASE_URL`. Debug: `http://10.0.2.2:8080/` (ghi đè bằng `-Psmartlib.debugApiUrl`). Release: `-Psmartlib.releaseApiUrl`, bắt buộc `https://` (mặc định `https://smartlibrary.invalid/`). Prefix `api/v1/` trong `ApiService` cho Auth/Student; Book/Card/Loan/Wallet còn path cũ `api/...` |
| Envelope / lỗi | `ApiEnvelope{data,page,error{code,message,requestId,fieldErrors}}`; `RemoteCalls` chuyển thành `Result{data,code,message,triesLeft,httpStatus,fieldErrors}` |
| Phiên | `utils/SessionManager`: `UserAccount` trong RAM, có `expire()` + listener. Credentials nằm riêng trong `network/CredentialStore` (RAM, chỉ header Basic) |
| Role | Backend `ADMIN`/`STUDENT` → app `Role.ADMIN`/`Role.USER` qua `Role.fromBackend`. `RoleGuard` + thuộc tính `access` trong nav_graph; bottom nav đổi theo role |
| Mock | `demo/MockBackend` + `DemoDataStore` (RAM) + `DemoSeeder`; độ trễ giả qua `MockExecutor`; công cụ demo ở `SettingsFragment` |

### 3.2 Sơ đồ CURRENT

```mermaid
flowchart LR
  subgraph Android
    F[Fragment] --> VM[ViewModel / LiveData]
    VM --> RP{RepositoryProvider}
    RP -->|REMOTE_AUTH| RA[RemoteAuthRepository]
    RP -->|REMOTE_STUDENTS| RS[RemoteStudentRepository]
    RP -->|USE_MOCK| MK[Mock*Repository<br/>Book, Card, Loan, Wallet, Tx, Recon]
    MK --> MB[(demo/MockBackend<br/>DemoDataStore RAM)]
    RA --> RC[RemoteCalls]
    RS --> RC
    RC --> RF[Retrofit + OkHttp]
    RF --> BI[BasicAuthInterceptor<br/>CredentialStore RAM]
  end
  BI -->|HTTP Basic<br/>/api/v1/auth/me<br/>/api/v1/students...| BE[Spring Boot Backend]
  BE --> DB[(MySQL)]
  BE -. Android chưa dùng .-> CG[CardGateway PC/SC] --> SIM[Java Card Simulator]
```

### 3.3 TARGET ARCHITECTURE (Master Spec §2, [CHỐT])

```mermaid
flowchart LR
  A[Android<br/>Fragment→VM→Remote*Repository] -->|REST + HTTP Basic| B[Spring Boot]
  B --> M[(MySQL: users, students, cards,<br/>card_operations, loans, wallet...)]
  B --> G[CardGateway<br/>card-sessions]
  G -->|APDU qua PC/SC| J[Java Card Applet<br/>trên Simulator]
  A -. KHÔNG APDU / NFC / WebSocket / MySQL trực tiếp .- J
```

Khác biệt chính giữa CURRENT và TARGET:
- Card Reader của Android vẫn là state machine phía client (`ReaderDeviceViewModel`), chưa có `sessionId`.
- Mọi lệnh thẻ vẫn mock.
- Mới code 6 trên khoảng 30 endpoint mục tiêu.

---

## 4. Complete Feature Status Matrix

Cột *Tested*: `MockHTTP` = MockWebServer; `Rules` = `LibraryRulesTest` (luật nghiệp vụ của **mock**); `—` = không có.

| ID | Feature | Screen | Logic | API | Status | Tested | Missing | Dependencies |
|---|---|---|---|---|---|---|---|---|
| U01 | Login/Logout | `LoginFragment`, `ProfileFragment.logout` | `AuthViewModel` → `RemoteAuthRepository.login/logout` | `GET /api/v1/auth/me` | **UNIT_TESTED** | MockHTTP 12 (`RemoteAuthRepositoryTest`) + 4 (`BasicAuthInterceptorTest`) | Chạy Backend thật; emulator | Backend chạy + tài khoản test |
| U02 | Home Dashboard | `StudentHomeFragment` | `StudentViewModel` (mock theo `readerId`) | — (cần loans/wallet/cards) | MOCK (tên hiển thị đã thật) | — | API loans/wallet | Backend + Applet (BORROW/BALANCE) |
| U03 | Student Profile | `ProfileFragment` (studentProfile) | `PatronViewModel.me` → `RemoteStudentRepository.me` | `GET /api/v1/students/me` | **UNIT_TESTED** | MockHTTP (`me_returnsAuthenticatedStudentsOwnProfile`, các test login STUDENT) | Backend thật | Backend |
| U04 | Digital Library Card | `MyCardFragment` | `CardViewModel` mock | Backend đã có `GET /students/{id}/cards`, `GET /cards/{id}` | MOCK | — | Tích hợp metadata thẻ | **Backend đã có API** (Android chưa dùng) |
| U05 | Book Search/Detail | `ExploreFragment`, `BookDetailFragment` | mock; `RemoteBookRepository` path cũ, đang tắt | — | MOCK | — | Backend chưa có API sách | Backend |
| U06 | Current Loans | `MyLoansFragment` | mock | — | MOCK (BLOCKED) | — | API loans | Backend + Applet BORROW/GET_BORROWED |
| U07 | Loan Detail/History | `LoanDetailFragment`, `LoanHistoryFragment` | mock | — | MOCK (BLOCKED) | — | API loans | Backend + Applet |
| U08 | Wallet & Fines | `WalletFragment` | mock | — | MOCK (BLOCKED) | — | API wallet | Applet TOPUP/PAY_FINE/GET_BALANCE |
| U09 | Tx History/Receipt | `WalletFragment` → `TxDetailFragment` | mock | — | MOCK (BLOCKED) | — | API transactions | Applet GET_HISTORY |
| U10 | Change PIN (SV) | — | — | — | **NOT_IMPLEMENTED** | — | Màn + luồng | Quyết định Project Lead (SV đổi PIN qua card-session ở quầy?) |
| U‑x1 | Cảnh báo quá hạn | StudentHome, MyLoans, LoanDetail | mock | — | MOCK | Rules (`loanLimitAndOverdue`, `overdueRoundsUp`) | API loans | Backend |
| U‑x2 | Tùy chọn thông báo | `ProfileFragment` (công tắc) | `static PREFS` trong RAM | — | UI_ONLY | — | Push/thông báo | Quyết định |
| U‑x3 | Muốn đọc | `BookDetailFragment` | `static Set` trong RAM | — | UI_ONLY | — | API | Quyết định |
| A01 | Admin Login | `LoginFragment`, `AdminMoreFragment` | như U01 | `GET /api/v1/auth/me` | **UNIT_TESTED** | như U01 | Backend thật | Backend |
| A02 | Quản lý độc giả | `PatronListFragment`, `PatronFormFragment` | `PatronViewModel.search/loadMore/create/update` → `RemoteStudentRepository` | `GET/POST /api/v1/students`, `PATCH /api/v1/students/{id}` | **UNIT_TESTED** | MockHTTP 15 (`RemoteStudentRepositoryTest`) | Backend thật; UI lọc classDepartment/sort | Backend |
| A03 | Chi tiết độc giả | `PatronDetailFragment` | `PatronViewModel.get` → `RemoteStudentRepository.get` | `GET /api/v1/students/{id}` | **UNIT_TESTED** (phần hồ sơ); phần thẻ/mượn ẩn ở Remote | MockHTTP (`get_unknownStudent_is404`) | Phần thẻ (`GET /students/{id}/cards` — Backend đã có) | Backend |
| A04 | Quản lý tài khoản | — | — | Backend đã có `POST /users`, `PATCH /users/{id}/status` | **NOT_IMPLEMENTED** | — | Màn + navigation | Phê duyệt thêm màn |
| B01 | Insert/Eject thẻ ảo | `ReaderFragment`, `CardPicker`, `ReaderDeviceViewModel.insert/eject` | state machine 8 trạng thái phía client | Backend đã có `GET /virtual-readers`, `POST/DELETE /card-sessions` | MOCK | — | `sessionId`, gọi card-session | **Backend sẵn sàng** (đã chạy Simulator thật) |
| B02 | Phát hành thẻ | `IssueCardFragment` (6 bước) | mock; **PUK sinh trên Android** (`genPuk`, SecureRandom) | `POST /cards/issue` — Backend **chưa triển khai** (chỉ là đề xuất, plan §4) | MOCK (BLOCKED) | — | Theo hợp đồng mới: Backend sinh CardID + PUK | Backend + quyết định OD-07/O-1/O-4 |
| B03 | GET_STATUS | `ReaderFragment.status()` | `ReaderDeviceViewModel.connect` → `cards().readInserted` (trả `SmartCard` đầy đủ) | Backend đã có `GET /card-sessions/{id}/status` → `ChipStatusResponse` | MOCK | — | DTO `ChipStatusResponse` | Backend sẵn sàng |
| B04 | VERIFY_PIN | `PinSheet`, `PinPadView`, bước PIN trong wizard | mock pinToken dùng 1 lần, TTL 2 phút | `POST /card-sessions/{id}/verify-pin` — **chưa triển khai** (plan §5) | MOCK (BLOCKED) | Rules (`pinRules` — luật của mock) | Bỏ pinToken | Backend |
| B05 | UNBLOCK (PUK) | `PukFragment` | mock 2 bước | chưa có | MOCK (BLOCKED) | — | 1 lệnh PUK + PIN mới (CC-12) | Backend (Applet đã có handler) |
| B06 | RENEW_CARD | `RenewFragment` | mock | chưa có | MOCK (BLOCKED) | — | Endpoint (CC-11) | **Applet chưa có INS 34** |
| B07 | Thu hồi thẻ | `CardDetailFragment` | mock | chưa có | MOCK | — | API revoke (chỉ DB) | Backend |
| B08 | Lịch sử thẻ | `CardDetailFragment`, `ReaderFragment.secured()` | mock | Backend có `GET /cards/{id}/operations` (metadata) | MOCK (BLOCKED một phần) | — | GET_HISTORY trên chip | Applet INS 46 |
| C01 | Hồ sơ mã hóa khi phát hành | `IssueCardFragment` | mock | thuộc `POST /cards/issue` | MOCK (BLOCKED) | — | — | như B02 |
| C02 | Đọc hồ sơ thẻ | `ReaderFragment.secured()`, `CardDetailFragment` | `cards().readProtected` (gộp nhiều dữ liệu) | `GET /card-sessions/{id}/profile` — chưa triển khai | MOCK (BLOCKED) | — | Tách endpoint (CC-08) | Backend (Applet GET_INFO đã có handler) |
| C03 | Sửa hồ sơ trên thẻ | `CardEditFragment` (profile) | mock; trường name/faculty/cohort | chưa có | MOCK (BLOCKED) | — | Trường theo spec (CC-20) | Backend (SET_INFO đã có handler) |
| C04 | Ảnh thẻ | `CardEditFragment` (photo), `utils/PhotoCompressor`, `PhotoViewModel` | Nén JPEG ≤ 3.072 B: code thật. Ghi thẻ: mock | chưa có | IMPLEMENTED_UNVERIFIED (nén) / MOCK (ghi) | — | Gửi bytes (CC-13) | Backend (SET_PHOTO đã có handler) |
| C05 | Đọc ảnh từ thẻ | — | — | chưa có | NOT_IMPLEMENTED | — | Màn/luồng | Backend (GET_PHOTO đã có handler) |
| D01–D04 | Sách: thêm/sửa/tra cứu/bản sao | `BookFormFragment`, `BookListFragment`, `AdminBookDetailFragment`, `CopyListFragment` | mock; Remote path cũ (tắt) | Backend chưa có | MOCK | — | API sách | Backend |
| D05 | Tồn kho | BookList / AdminBookDetail / CopyList | mock | — | MOCK | — | Trạng thái `RESERVED` | Backend |
| E01 | Mượn sách | `BorrowFragment` (6 bước) | mock | — | MOCK (BLOCKED) | Rules (`loanLimitAndOverdue`, `debtThreshold`) | API + idempotency | **Applet INS 40** |
| E02 | Trả sách | `ReturnFragment` (7 bước) | mock | — | MOCK (BLOCKED) | Rules (`overdueRoundsUp`, `fineDeductsBalanceFirst`) | API | **Applet INS 42** |
| E‑x | Lượt mượn đang hoạt động | `ActiveLoansFragment` | mock; "Nhắc trả" chỉ hiện toast | — | MOCK / UI_ONLY (nút) | — | — | Backend |
| F01 | Nạp tiền | `FinanceFragment` | mock | — | MOCK (BLOCKED) | Rules (`walletRules`) | API | **Applet INS 50** |
| F02 | Trả phạt | `FinanceFragment` | mock | — | MOCK (BLOCKED) | — | API | **Applet INS 52** |
| F03 | Số dư/nợ | CardDetail, Reader, FinOverview | mock | — | MOCK (BLOCKED) | — | — | **Applet INS 54** |
| F04 | Lịch sử tài chính | `TxListFragment`, `WalletFragment` | mock | — | MOCK | — | API | Backend |
| F05 | Biên lai | `TxDetailFragment`, `WizardFragment.done` | mock | — | MOCK | — | receipt/counter thật | Backend + Applet |
| G01 | Nhật ký giao dịch | `TxListFragment`, `TxDetailFragment` | mock | — | MOCK | — | API | Backend |
| G02 | Đối soát counter | `ReconListFragment`, `ReconDetailFragment` | mock | — | MOCK | — | API, enum theo spec | Backend |
| G03 | Đối soát số dư/nợ | — | — | — | NOT_IMPLEMENTED (một phần) | — | BALANCE/DEBT_MISMATCH | Backend + Applet |
| G04 | Cảnh báo đối soát | AdminHome, `NotificationsFragment`, ReconList | mock | — | MOCK | — | API | Backend |
| G05 | Thẻ đã thu hồi | `CardListFragment` (chip lọc) | mock | Backend có `GET /cards?managementStatus=` | MOCK | — | Tích hợp metadata | Backend sẵn sàng |

**Tổng:**

| Trạng thái | Số mục | Mục |
|---|---:|---|
| UNIT_TESTED | 5 | U01, U03, A01, A02, A03 |
| MOCK | 36 | trong đó 17 bị BLOCKED (Backend chưa có API hoặc Applet chưa có handler) |
| UI_ONLY | 2 | U-x2, U-x3 |
| IMPLEMENTED_UNVERIFIED | 1 (một phần) | C04 — nén ảnh |
| NOT_IMPLEMENTED | 4 | U10, A04, C05, G03 (một phần) |
| BACKEND_INTEGRATED | 0 | — |
| END_TO_END_VERIFIED | 0 | — |

### 4.1 Trả lời 8 câu hỏi

1. **Số màn hình:** **40 destination** trong `nav_graph.xml`. Chúng do **39 lớp Fragment** đảm nhận (`ProfileFragment` dùng cho cả `studentProfile` và `adminProfile`). Ngoài ra có 1 lớp nền `WizardFragment` và 1 Activity.
2. **Màn có chức năng thật (đã code REST, chưa xác minh với Backend thật):** **6** — `login`, `studentProfile`, `adminProfile` (dữ liệu phiên), `patrons`, `patronDetail` (phần hồ sơ), `patronForm`.
3. **Màn vẫn dùng mock:** **32**. Hai màn còn lại không có dữ liệu nghiệp vụ: `splash` và `settings` (công cụ Chế độ Demo).
4. **API Backend đã gọi thật:** **0** endpoint được xác minh với Backend đang chạy. **6** endpoint đã code và có Mock HTTP test: `auth/me`, `students/me`, `students` GET/POST, `students/{id}` GET/PATCH.
5. **Nút chưa hoạt động thật:**
   - "Nhắc trả" (`LoanDetailFragment`/`ActiveLoansFragment`) — chỉ hiện toast mô phỏng.
   - Công tắc cài đặt trong `ProfileFragment` — chỉ lưu vào `static PREFS`. Sinh viên: nhắc hạn, sách mới, vân tay. Thủ thư: âm báo, tự ngắt, in biên lai, khóa phiên 5 phút.
   - "Muốn đọc" (`BookDetailFragment`) — chỉ lưu trong RAM.
   - Mọi nút ghi thẻ/mượn/trả/nạp/phạt/phát hành/PIN/PUK đều chạy, nhưng chỉ trên mock.
6. **User flow còn thiếu:** U10 sinh viên đổi PIN; A04 quản lý tài khoản (tạo tài khoản cho SV, khóa/mở); C05 đọc ảnh từ thẻ; G03 đối soát số dư/nợ; màn thông báo cho SV; luồng REVOKE/REPLACE thẻ khi mất PUK; luồng đối soát phát hành `ISSUE_OUTCOME_UNKNOWN`.
7. **UI đã có nhưng chưa thể kết nối Backend:**
   - **Backend chưa có API:** Sách (D01–D05, U05); Mượn/Trả (E01–E02, U06–U07); Ví (F01–F05, U08–U09); Giao dịch/Đối soát (G01–G04); VERIFY_PIN, GET_INFO, ISSUE, UNBLOCK, RENEW, SET_INFO, SET_PHOTO.
   - **Backend đã có API nhưng Android chưa nối:**
     - `virtual-readers`, `card-sessions` → B01, B03.
     - Metadata thẻ `GET /cards`, `/cards/{id}`, `/students/{id}/cards`, `/cards/{id}/operations` → U04, A03 (phần thẻ), G05, một phần B08.
     - `POST /users`, `PATCH /users/{id}/status` → A04.
8. **Thay đổi chưa commit có nguy cơ mất:** **Có — toàn bộ** (xem §2). Gồm 45 file sửa, 1 file xóa và 26 mục untracked; trong đó có toàn bộ Phase 1, 33 test mới và tài liệu.

---

## 5. Screen/Navigation Status

| Nhóm | Destination | Dữ liệu |
|---|---|---|
| Hệ thống (3) | `splash`, `login`, `settings` | `login` dùng REST (UNIT_TESTED); `splash`/`settings` không có dữ liệu nghiệp vụ |
| Sinh viên (10) | `studentHome`, `explore`, `bookDetail`, `myLoans`, `loanHistory`, `myCard`, `wallet`, `studentProfile`, `loanDetail`, `txDetail` | Chỉ `studentProfile` dùng REST; còn lại mock + banner |
| Thủ thư (27) | `adminHome`, `reader`, `borrow`, `adminMore`, `returnBook`, `activeLoans`, `finance`, `finOverview`, `cards`, `cardDetail`, `cardEdit`, `issueCard`, `changePin`, `puk`, `renew`, `patrons`, `patronDetail`, `patronForm`, `books`, `adminBookDetail`, `bookForm`, `copies`, `txList`, `recon`, `reconDetail`, `notifications`, `adminProfile` | `patrons`, `patronDetail`, `patronForm` dùng REST; `adminProfile` dùng dữ liệu phiên thật; còn lại mock + banner |

- **Điều hướng theo role:** role lấy từ `/auth/me` (chế độ Remote). `RoleGuard` chặn theo `access`; bottom nav đổi menu theo role.
- **401 giữa phiên:** `SessionManager.expire()` → `MainActivity.onSessionExpired()` → màn `login` (xóa back stack).
- **Banner mô phỏng:** `activity_main.sim_banner`; danh sách màn dùng dữ liệu thật nằm ở `MainActivity.REAL_DATA`.
- **Chưa kiểm tra điều hướng trên emulator hay thiết bị** (emulator offline).

---

## 6. REST API Integration Status

| # | Endpoint Backend (16, theo `BACKEND_IMPLEMENTATION_STATUS.md`) | Backend | Android | Bằng chứng Android |
|---|---|---|---|---|
| 1 | `GET /api/v1/auth/me` | Done + Tested | **CODED + UNIT_TESTED** | `ApiService.me`, `RemoteAuthRepository.login`, `RemoteAuthRepositoryTest` |
| 2 | `GET /api/v1/students/me` | Done + Tested | **CODED + UNIT_TESTED** | `RemoteStudentRepository.me` |
| 3 | `GET /api/v1/students` | Done + Tested | **CODED + UNIT_TESTED** | `RemoteStudentRepository.search` |
| 4 | `GET /api/v1/students/{id}` | Done + Tested | **CODED + UNIT_TESTED** | `RemoteStudentRepository.get` |
| 5 | `POST /api/v1/students` | Done + Tested | **CODED + UNIT_TESTED** | `RemoteStudentRepository.create` |
| 6 | `PATCH /api/v1/students/{id}` | Done + Tested | **CODED + UNIT_TESTED** | `RemoteStudentRepository.update` |
| 7–8 | `POST /api/v1/users`, `PATCH /api/v1/users/{id}/status` | Done + Tested | NOT_IMPLEMENTED | — |
| 9–12 | `GET /cards`, `GET /cards/{id}`, `GET /students/{id}/cards`, `GET /cards/{id}/operations` | Done + Tested | NOT_IMPLEMENTED | — |
| 13 | `GET /virtual-readers` | Done, đã chạy với Simulator thật | NOT_IMPLEMENTED | — |
| 14–16 | `POST /card-sessions`, `GET /card-sessions/{id}/status`, `DELETE /card-sessions/{id}` | Done, 8/8 test REST với Simulator thật | NOT_IMPLEMENTED | — |

**Endpoint Android còn khai báo theo bản nháp cũ (Backend chưa có):**
- 7 endpoint Book/Copy (`RemoteBookRepository`, đang tắt).
- 5 endpoint chỉ khai báo: `api/cards/{id}`, `api/cards/{id}/verify-pin`, `api/circulation/borrow`, `api/wallet/top-up`, `api/wallet/pay-fine`.

**Backend chưa phát hành REST contract tổng dạng `REST_API_CONTRACT_v1.md`.** Hợp đồng hiện lấy từ source Backend và `BACKEND_IMPLEMENTATION_STATUS.md`.

> ⚠️ Bảng xung đột hợp đồng (§5) trong `BACKEND_IMPLEMENTATION_STATUS.md` vẫn ghi Android dùng `api/...`, `POST api/auth/login` và envelope `{success,...}`. Thông tin này **đã cũ**: các điểm đó đã được xử lý trong working tree Android (nhưng chưa commit).

---

## 7. Authentication Status (Phase 1)

| Hạng mục | Đã code? | MockWebServer? | Backend thật? | Emulator? | Blocker |
|---|---|---|---|---|---|
| HTTP Basic Authentication | ✅ `CredentialStore`, `BasicAuthInterceptor`, `ApiClient` | ✅ `BasicAuthInterceptorTest` (4): header UTF-8, không gửi sang host khác | ❌ | ❌ | Backend không chạy; emulator offline |
| `GET /api/v1/auth/me` | ✅ `RemoteAuthRepository.login` | ✅ ADMIN/STUDENT thành công, 401 INVALID_CREDENTIALS, ACCOUNT_LOCKED, ACCOUNT_DISABLED, role lạ, mất mạng, logout, đăng nhập lại thất bại | ❌ | ❌ | Như trên, thêm: chưa có tài khoản test cho Android (Backend tạo admin qua biến môi trường) |
| Role-based navigation từ Backend | ✅ `Role.fromBackend`, `LoginFragment.enter`, `RoleGuard` | ✅ mapping role. Điều hướng UI: ❌ chưa có UI test | ❌ | ❌ | Chưa có instrumented test; emulator offline |
| `GET /api/v1/students/me` | ✅ | ✅ | ❌ | ❌ | Như trên |
| `POST/GET/PATCH /api/v1/students` | ✅ | ✅ 201, phân trang, tìm kiếm, sort whitelist, 409, 400 + fieldErrors, 404, 403, PATCH chỉ gửi trường đã đổi | ❌ | ❌ | Như trên |
| Error handling 401/403/409/422 | ✅ `RemoteCalls.parseError/message` | ✅ 401, 403, 409, 400, 404, 500, body không phải JSON. **422 chỉ có nhánh code, chưa có test riêng** (Student API không trả 422) | ❌ | ❌ | — |

**Bảo mật đã đảm bảo trong code:**
- Không dùng JWT.
- Không lưu credentials xuống đĩa.
- Không log header Authorization hay mật khẩu.
- Logout xóa credentials và phiên.
- Cleartext chỉ mở ở bản debug, cho `10.0.2.2`, `localhost`, `127.0.0.1`.

---

## 8. Card Reader Status

### 8.1 Ba thành phần được hỏi

| Thành phần | Trạng thái thực tế |
|---|---|
| `viewmodel/ReaderDeviceViewModel` | State machine **chỉ ở client**: `EMPTY, PLACING, INSERTING, CONNECTING, CONNECTED, ERROR, REMOVING, REMOVED`, với độ trễ giả (`postDelayed`). `insert(SmartCard)` → `connect()` gọi `RepositoryProvider.cards().readInserted(cardId)` (mock, trả `SmartCard` đầy đủ). `eject()` chỉ đổi trạng thái. **Không có `sessionId`**, không gọi `card-sessions`. Scope theo Activity (dùng chung giữa các màn) |
| `ui/admin/card/ReaderFragment` | UI đầu đọc ảo: chọn thẻ (`CardPicker`), hiển thị 4 trường GET_STATUS + tên/MSSV, nhập PIN (`PinSheet`) rồi vào `secured()` để hiển thị dữ liệu bảo vệ (mock `readProtected`). Toàn bộ dữ liệu là mock. Hint ô PIN hiển thị PIN demo |
| `ui/admin/card/IssueCardFragment` | Wizard 6 bước: chọn SV từ **bộ demo** (`demoReaders()`), chọn thẻ trắng mock, thời hạn, PIN×2, PUK, ảnh. **PUK sinh trên Android** (`genPuk()`, `SecureRandom`) — **mâu thuẫn** với đề xuất Backend (Backend sinh PUK, trả một lần). Xóa PIN/PUK khỏi biến sau khi ghi. Không gửi `sessionId`, không có `idempotencyKey` |

### 8.2 Theo từng luồng

| Flow | UI | Mock/API | API cần | Backend đã có? (bằng chứng) | Phụ thuộc Applet | Thay đổi khi chuyển sang Card Session thật |
|---|---|---|---|---|---|---|
| Insert Card | ✅ `ReaderFragment`, `CardPicker` | Mock | `GET /virtual-readers`, `POST /card-sessions {readerName?, cardId?}` | ✅ (Simulator thật, 03/12) | SELECT (đã có) | Thay `insert/connect` bằng POST; lưu `sessionId`, `idleExpiresAt`; xử lý 409 `CARD_READER_BUSY`, `CARD_NOT_PRESENT`, 404 `CARD_READER_NOT_FOUND`, `CARD_MISMATCH` |
| Eject Card | ✅ | Mock | `DELETE /card-sessions/{id}` | ✅ | — | Gọi DELETE khi rút thẻ/thoát màn; xử lý phiên hết hạn sau 2 phút không dùng (404 `CARD_SESSION_NOT_FOUND`) |
| GET_STATUS | ✅ | Mock (trả `SmartCard` đầy đủ) | `GET /card-sessions/{id}/status` → `{cardUid, appletState, pinTriesLeft, pukTriesLeft, readAt, cardId, studentId}` | ✅ | INS 04 đã có handler (Contract ghi cần sửa trạng thái destroyed) | DTO mới; map `BLANK/ACTIVE/PIN_BLOCKED/DESTROYED` thay cho `CardStatus` gộp; tên/MSSV lấy qua `cardId/studentId` + API DB |
| ISSUE_CARD | ✅ `IssueCardFragment` | Mock | `POST /cards/issue {studentId, sessionId, initialPin, expiresOn, idempotencyKey}` → 201 kèm PUK một lần, hoặc 202 `ISSUE_OUTCOME_UNKNOWN` | ⏳ chỉ là đề xuất (plan §4) | INS 01 đã có handler; PASS trên Oracle, chưa chạy trên JCIDE | Bỏ `genPuk`; bỏ chọn thẻ trắng mock (dùng phiên); hiển thị PUK một lần, không lưu; thêm luồng UNKNOWN/đối soát |
| VERIFY_PIN | ✅ `PinSheet`, wizard | Mock pinToken | `POST /card-sessions/{id}/verify-pin {pin}` → `{verified, pinTriesLeft?}` | ⏳ kế hoạch (plan §5) | INS 20 đã có handler | Bỏ pinToken khỏi DTO/ViewModel; phiên PIN gắn với card-session; xử lý 422 `CARD_PIN_INCORRECT` + số lần còn lại, 409 `CARD_PIN_BLOCKED` |
| GET_INFO | ✅ `ReaderFragment.secured()`, `CardDetailFragment` | Mock gộp | `GET /card-sessions/{id}/profile` | ⏳ kế hoạch | INS 30 đã có handler | Tách khỏi `readProtected` gộp; xử lý 409 `CARD_PIN_NOT_VERIFIED` |
| CHANGE_PIN | ✅ `ChangePinFragment` (ADMIN) | Mock | Backend chưa đặc tả | ❌ | INS 24 đã có handler | Chạy theo card-session; không tăng counter (CC-16) |
| UNBLOCK | ✅ `PukFragment` | Mock 2 bước | Backend chưa đặc tả | ❌ | INS 2C đã có handler | Gộp thành 1 bước PUK + PIN mới (CC-12) |
| RENEW_CARD | ✅ `RenewFragment` | Mock | chưa chốt (CC-11) | ❌ | **INS 34 chưa có handler** | BLOCKED |
| BORROW/RETURN | ✅ `BorrowFragment`, `ReturnFragment` | Mock | `/loans/borrow`, `/loans/return` (spec đề xuất) | ❌ (Backend: "không triển khai vì Applet chưa có handler") | **INS 40/42/44 chưa có** | BLOCKED; cần thêm `sessionId`, `idempotencyKey`, xử lý UNKNOWN |
| TOPUP/PAY_FINE | ✅ `FinanceFragment` | Mock | `/wallet/topups`, `/wallet/fine-payments` (spec) | ❌ | **INS 50/52/54 chưa có** | BLOCKED |
| Reconciliation | ✅ `ReconList/ReconDetail`, `TxList` | Mock | `/reconciliation/...`; phía Backend `card_operations` + UNKNOWN mới ở mức thiết kế | ❌ | GET_HISTORY (INS 46) chưa có | Theo mô hình `card_operations`: PREPARED → IN_FLIGHT → SUCCEEDED/FAILED/UNKNOWN → RECONCILED |

---

## 9. Tests & Evidence

| Loại | Lệnh / bằng chứng | Kết quả |
|---|---|---|
| Build gần nhất (03/12, khoảng 09:50) | `./gradlew assembleDebug` (Remote) và `./gradlew -Psmartlib.remoteAuth=false assembleDebug` (Demo) | ✅ BUILD SUCCESSFUL; APK `app/build/outputs/apk/debug/app-debug.apk` build ở chế độ Remote |
| Unit tests | `./gradlew testDebugUnitTest`. Chạy lại khi lập báo cáo: Gradle báo **UP-TO-DATE** (source không đổi) nên dùng lại kết quả lần chạy lúc 09:49 | ✅ **39/39**: LibraryRulesTest 6, RemoteAuthRepositoryTest 12, RemoteStudentRepositoryTest 15, BasicAuthInterceptorTest 4, FmtIsoTest 2 |
| Mock HTTP tests | MockWebServer 3.14.9, JSON lấy từ `BACKEND_IMPLEMENTATION_REPORT.md` | 31 test HTTP (12 auth + 15 student + 4 interceptor) — **không phải Backend thật** |
| Real Backend integration | `curl http://localhost:8080/api/v1/auth/me` | ❌ không kết nối được (Backend không chạy) — **0 test** |
| UI / instrumented tests | `app/src/androidTest` chỉ có file mẫu | ❌ **0 test có ý nghĩa** |
| Emulator | `adb devices` → `emulator-5554 offline` | ❌ **chưa chạy** |
| Lint | `./gradlew lintDebug` (02/12) treo hơn 30 phút ở bước `lintAnalyzeDebug*` vì máy còn khoảng 0,5 GB RAM; đã dừng | ❌ **chưa có kết quả — không kết luận PASS**. Lần này không chạy lại để tránh treo máy |

---

## 10. Bugs & Technical Debt

| # | Mức | Vấn đề | Bằng chứng | Ảnh hưởng demo |
|---|---|---|---|---|
| T1 | **Cao** | Toàn bộ thay đổi chưa commit; repo chỉ có 1 commit | §2 | Mất code nếu reset/clean |
| T2 | Cao | PIN/PUK demo hiển thị trong hint của UI, kể cả khi đăng nhập Remote | `PinSheet:61`, `WizardFragment:78`, `PukFragment:81`, `RenewFragment:168` | Trái quy tắc "không đưa PIN/PUK demo vào screenshot"; dễ bị chụp khi demo |
| T3 | Cao | PUK sinh trên Android | `IssueCardFragment.genPuk` | Trái đề xuất Backend (Backend sinh, trả một lần) |
| T4 | Trung bình | SV thật đăng nhập → các màn Thẻ/Mượn/Ví tra mock theo `studentId` thật → thường trống hoặc báo "chưa có thẻ" | `StudentViewModel.refresh` | Gây hiểu nhầm khi demo (đã có banner) |
| T5 | Trung bình (rủi ro, chưa tái hiện) | Phiên chỉ nằm trong RAM. Sau khi Android hủy tiến trình rồi khôi phục, một số màn gọi `SessionManager.get().user()` mà không kiểm tra null | `ProfileFragment`, `StudentHomeFragment:53`, `AdminHomeFragment:52` | Có thể crash khi quay lại app sau thời gian dài; `RoleGuard` có chuyển về login nhưng có thể chạy sau `onViewCreated` |
| T6 | Trung bình | Card Reader không có `sessionId`; `readInserted` trả `SmartCard` đầy đủ (gồm số dư, hash) | `ReaderDeviceViewModel`, `CardRepository.readInserted` | Phải sửa khi tích hợp card-session |
| T7 | Trung bình | `CardStatus` gộp 3 loại trạng thái (applet/management/issuance) | `model/CardStatus` | CC-15 |
| T8 | Trung bình | `TxType.writesCard` tăng counter cho CHANGE_PIN/UNBLOCK/PROFILE/PHOTO | `model/TxType`, `MockBackend` | CC-16 |
| T9 | Thấp | PATCH không xóa được giá trị (null = giữ nguyên) | `PatronFormFragment.saveRemote` chặn và báo lỗi tại trường | Hạn chế nghiệp vụ |
| T10 | Thấp | Tín hiệu đổi dữ liệu mock (`observeData`) cũng làm màn REST tải lại | `BaseFragment.observeData`, `PatronListFragment` | Request thừa |
| T11 | Thấp | Lint chưa từng chạy xong | §9 | Chưa biết cảnh báo |
| T12 | Thấp | APDU Contract chưa nằm trong repo | thư mục Downloads | Agent khác clone về không có |
| T13 | Thấp | URL release mặc định là `https://smartlibrary.invalid/` | `app/build.gradle.kts` | Phải truyền `smartlib.releaseApiUrl` khi build release |
| T14 | Thấp | Chưa có `idempotencyKey` cho lệnh ghi nào | `CardRepository`, `LoanRepository`, `WalletRepository` | CC-19 |

---

## 11. Contract Conflicts

Backend chưa xác nhận một REST contract tổng dưới dạng tài liệu riêng.
- Cột "Required Backend Contract" lấy từ **source Backend + `BACKEND_IMPLEMENTATION_STATUS.md` / `CARD_GATEWAY_INTEGRATION_PLAN.md` (03/12)**.
- Các mục ghi "spec" là Master Spec (mức đề xuất).
- **Lần này không sửa contract.**

| Conflict | Current Android | Required Backend Contract | Proposed Decision | Owner | Blocker |
|---|---|---|---|---|---|
| CC-01 Base path | Auth/Student: `api/v1/...` ✅; Book/Card/Loan/Wallet: `api/...` | `/api/v1` | Giữ nguyên; chuyển dần theo module khi Backend có API | Android | — |
| CC-02 Login | `GET /api/v1/auth/me` + Basic ✅ (đã xóa `POST api/auth/login`) | = | Đóng | — | — |
| CC-03 Role | `Role.fromBackend`: `STUDENT`→`USER` ✅ | `ADMIN`/`STUDENT` | Đóng (có thể đổi tên enum sau, không bắt buộc) | — | — |
| CC-04 Envelope | `{data,page,error}` ✅ | = (`fieldErrors` khi lỗi validation) | Đóng; Backend cần cập nhật bảng xung đột đã cũ | Backend (tài liệu) | — |
| CC-05 VERIFY_PIN | pinToken giả dùng 1 lần (mock) | `POST /card-sessions/{id}/verify-pin {pin}` → `{verified, pinTriesLeft?}` (kế hoạch) | Bỏ pinToken; PIN gắn với phiên | Backend → Android | Backend chưa triển khai |
| CC-06 Card Session ID | Không có (`ReaderDeviceViewModel` phía client) | `POST/GET status/DELETE /card-sessions`, `sessionId` UUID, hết hạn sau 2 phút không dùng | Android tích hợp ngay | Android | Chốt body (dòng dưới) |
| CC-06b Body mở phiên | — | Backend `{readerName?, cardId?}`; spec `{cardId, readerKey}` | Theo Backend hiện tại | Project Lead/Backend | Spec cần cập nhật |
| CC-07 CardStatusResponse | `SmartCard` đầy đủ | `ChipStatusResponse{cardUid, appletState, pinTriesLeft, pukTriesLeft, readAt, cardId, studentId}` | DTO riêng, không lấy số dư/hash | Android | — |
| CC-08 Dữ liệu bảo vệ | 1 lời gọi `readProtected` | `GET /card-sessions/{id}/profile` (kế hoạch); photo/borrowed/history/balance chưa có | Tách theo endpoint | Backend → Android | Backend; Applet (history/balance) |
| CC-09 Borrow | `circulation/borrow {cardId,copyId,pinToken}` | spec `/loans/borrow {sessionId,studentId,bookCopyId,idempotencyKey}` — Backend "không triển khai" | Chờ | Backend | **Applet INS 40/42** |
| CC-10 Nạp/phạt | `wallet/top-up`, `wallet/pay-fine` | spec `wallet/topups`, `wallet/fine-payments` — chưa có | Chờ | Backend | **Applet INS 50/52/54** |
| CC-11 Renew | `renew(cardId, puk, newExpiry)` | spec `/card-sessions/{id}/renew` vs `/cards/{id}/renew` — chưa chốt | Dùng card-session (RENEW là lệnh APDU) | Project Lead | **Applet INS 34** |
| CC-12 UNBLOCK | 2 bước | 1 lệnh PUK + PIN mới (theo Contract); Backend chưa đặc tả | Gộp thành 1 bước | Backend → Android | Backend |
| CC-13 Ảnh | Gửi URI + kích thước | bytes JPEG ≤ 3.072 B; định dạng truyền chưa chốt | multipart hoặc base64 | Backend | Backend |
| CC-14 CardID/ID | String (`"c1"`, `cardNo`) | PK số (`cardId`), `cardUid` 16 hex; **Backend sinh CardID bằng SecureRandom** (OD-07, plan §4.3) | Theo Backend; cập nhật spec §6.5 | Project Lead | Chốt OD-07 |
| CC-15 Trạng thái thẻ | `CardStatus` gộp | `appletState` (BLANK/ACTIVE/PIN_BLOCKED/DESTROYED), `managementStatus`, `issuanceStatus`, `current`, `expiresOn` | Tách model | Android | — |
| CC-16 Loại giao dịch | `TxType` + tăng counter cho CHANGE_PIN… | `card_operations.operation_type`; counter chỉ cho lệnh có receipt | Tách operation và transaction | Android + Backend | — |
| CC-17 ISSUE_CARD | `issue(cardId, readerId, pin, puk, years, photoUri)`; **PUK do Android sinh** | Đề xuất `POST /cards/issue {studentId, sessionId, initialPin, expiresOn, idempotencyKey}`; PUK do Backend sinh, trả **một lần**; 202 `ISSUE_OUTCOME_UNKNOWN` | Theo đề xuất Backend sau khi chốt | Project Lead + Backend | O-1, O-2, O-4, OD-07 |
| CC-18 Đối soát | recheck/escalate theo issueId | `POST /cards/{id}/reconcile-issue` (đề xuất riêng cho ISSUE); đối soát chung chưa có | Chờ | Backend | — |
| CC-19 Idempotency | Không có | `idempotencyKey` (≤ 80 ký tự) cho lệnh ghi; gửi lại cùng key trả kết quả cũ, **không trả lại PUK** | Sinh UUID cho mỗi thao tác ở ViewModel, giữ nguyên khi thử lại thủ công | Android | — |
| CC-20 Hồ sơ trên thẻ | name, faculty, cohort | 100 B: name, birthDate BCD (`00000000` khi null — chờ O-1), classDepartment… | Theo Backend | Android | O-1 |
| CC-21 Hồ sơ MySQL | Remote ✅ theo Backend; Demo giữ form cũ | `studentCode` 4–12 ký tự, `fullName`, `dateOfBirth`, `classDepartment`, `avatarUrl` | Đóng | — | — |
| CC-22 Xóa giá trị qua PATCH | Chặn ở client | null = giữ nguyên | Backend xác nhận có hỗ trợ xóa hay không | Backend | — |
| CC-23 Số endpoint | — | 16 (tài liệu Backend 03/12 đã xác nhận) | Đóng | — | — |
| OD-04 Tên ErrorCode | Dùng nguyên code Backend (`INVALID_CREDENTIALS`, `CARD_NOT_PRESENT`…) | Backend vs spec đề xuất `AUTH_INVALID_CREDENTIALS`… | **Đề xuất giữ tên của Backend** (đã chạy, đã có test) | Project Lead | — |
| PUK | Android sinh PUK; hint hiển thị PUK demo | Backend sinh; hiển thị một lần; không lưu MySQL; mất response = mất PUK (O-4) | Chấp nhận mô hình Backend + màn hiển thị PUK một lần có bước xác nhận | Project Lead | O-4 |
| UNKNOWN operation | `UNKNOWN_RESULT` mock + bật giả lập trong Settings | `card_operations` UNKNOWN: không retry, hủy phiên, đối soát bằng GET_STATUS | Android không tự retry, chuyển sang màn đối soát | Android + Backend | Backend mới ở mức thiết kế |

---

## 12. External Dependencies

### CẦN BACKEND

**Cần ngay:**
- Backend chạy được trên máy dev.
- 1 tài khoản ADMIN và 1 tài khoản STUDENT để test, bàn giao ngoài repo, không ghi vào tài liệu.
- Xác nhận base URL `http://10.0.2.2:8080/` cho emulator.

**Endpoint Android cần nhưng Backend chưa có:**
- Trên card-session: `POST /card-sessions/{id}/verify-pin`, `GET /card-sessions/{id}/profile`.
- Phát hành: `POST /cards/issue` (+ `reconcile-issue`).
- Lệnh thẻ khác: UNBLOCK, CHANGE_PIN, SET_INFO / SET_PHOTO / GET_PHOTO.
- Chỉ DB: thu hồi thẻ; API sách/bản sao.
- Sau khi Applet có handler: loans, wallet, transactions, reconciliation.

**DTO cần chốt:**
- Response verify-pin (`verified`, `pinTriesLeft`).
- Profile 100 B đã giải mã: tên các trường, cách biểu diễn ngày sinh rỗng.
- Response phát hành thẻ: PUK một lần, `operationStatus`.
- Lỗi validation dạng `fieldErrors` cho card-session.

**ErrorCode mới cần công bố (đang ở mức đề xuất):** `CARD_PIN_INCORRECT`, `CARD_PIN_BLOCKED`, `CARD_PIN_NOT_VERIFIED`, `CARD_NOT_BLANK`, `CARD_ALREADY_EXISTS`, `ISSUE_OUTCOME_UNKNOWN`.

**Chưa đủ contract:**
- Xóa trường qua PATCH.
- Quyền STUDENT với `/cards/{id}/operations`.
- Body `POST /card-sessions` so với spec.
- Bảng xung đột đã cũ trong tài liệu Backend cần cập nhật.

### CẦN APPLET

**UI phụ thuộc Applet:**
- **Handler đã có**, mới PASS trên Oracle; trên JCIDE mới chạy SELECT + GET_STATUS: Phát hành thẻ, PIN/PUK, đọc/sửa hồ sơ và ảnh.
- **Chưa có handler (8 INS):** RENEW, BORROW, RETURN, GET_BORROWED, GET_HISTORY, TOPUP, PAY_FINE, GET_BALANCE.

**Android thực sự cần biết:**
- `appletState`, `pinTriesLeft`, `pukTriesLeft`.
- CardID (lấy qua Backend).
- Các trạng thái lỗi PIN: sai + số lần còn lại, bị khóa, chưa xác thực.
- Hồ sơ đã giải mã.
- Số dư/nợ/sách đang mượn, khi đã có handler.

**Giả định sai hoặc cần sửa ở Android:**
1. **Phiên PIN:** Android coi phiên PIN là token phía Backend dùng 1 lần. Thực tế phiên PIN nằm trên Applet, gắn với kết nối thẻ (card-session), và bị reset khi đóng phiên hoặc khi GET_INFO lỗi.
2. **UNBLOCK:** Android làm 2 bước; thực tế là 1 lệnh PUK + PIN mới.
3. **PUK:** Android tự sinh; theo đề xuất là Backend sinh.
4. **Trạng thái thẻ:** Android coi `EXPIRED`/`REVOKED` là trạng thái chip. Thực tế chip chỉ có BLANK/ACTIVE/PIN_BLOCKED/DESTROYED; hết hạn/thu hồi là trạng thái quản lý trong MySQL.
5. **Counter:** Android cho CHANGE_PIN/UNBLOCK/PROFILE/PHOTO tăng counter. Cần xác nhận với Applet, vì theo Contract counter chỉ áp dụng cho giao dịch có receipt.

### CẦN PROJECT LEAD CHỐT
Xem §13.

---

## 13. Decisions Required

| # | Quyết định | Đề xuất của Android |
|---|---|---|
| D1 | Cho phép tạo nhánh tính năng + commit/push Phase 1 và đợt đồng bộ UI | **Nên làm ngay** |
| D2 | OD-04: tên ErrorCode | Giữ tên Backend hiện tại |
| D3 | OD-07: Backend sinh CardID (SecureRandom) | Đồng ý; cập nhật spec §6.5 |
| D4 | O-4: PUK chỉ hiển thị một lần; mất response = mất PUK, xử lý bằng thu hồi/phát hành lại | Chấp nhận cho v1; Android làm màn xác nhận "đã ghi lại PUK" |
| D5 | O-1: SV chưa có ngày sinh khi phát hành thẻ | Bắt buộc nhập ngày sinh trước khi phát hành (Backend trả 422) để tránh giá trị mơ hồ `00000000` |
| D6 | Body `POST /card-sessions`: `{readerName?, cardId?}` (Backend) vs `{cardId, readerKey}` (spec) | Theo Backend |
| D7 | U10: SV đổi PIN bằng cách nào (chỉ tại quầy qua card-session của thủ thư?) | Chỉ tại quầy cho v1 (ADMIN mở phiên, SV nhập PIN) |
| D8 | CC-11: endpoint Renew | `/card-sessions/{id}/renew` |
| D9 | STUDENT có được xem `/cards/{id}/operations` không | Cho xem, chỉ thẻ của chính mình |
| D10 | A04: thêm màn quản lý tài khoản (thay đổi navigation) | Đồng ý, làm ở Phase 2 |
| D11 | Có giữ Chế độ Demo + banner trong bản nộp cuối không; có cần "ghi nhớ đăng nhập" (Keystore) không | Giữ Demo sau cờ Gradle; không làm ghi nhớ đăng nhập ở v1 |
| D12 | Bỏ hint PIN/PUK demo khỏi UI | Bỏ, ít nhất ở chế độ Remote |

---

## 14. Recommended Next Milestones

| Priority | Task | Dependencies | Files | Acceptance Criteria | Can Start Now |
|---|---|---|---|---|---|
| P0 | **M1. Bảo toàn code:** tạo nhánh `feature/phase1-backend-auth-students`, 2 commit (UI sync 02/12, Phase 1 03/12), push | D1 (người dùng cho phép) | toàn repo | `git status` sạch; remote có nhánh; build + 39 test pass trên nhánh | ✅ sau khi được phép |
| P0 | **M2. Xác minh Phase 1 với Backend thật** trên emulator | Backend chạy + 2 tài khoản test; emulator khởi động được | Không sửa code, trừ khi phát hiện lỗi | Có log/screenshot cho: login ADMIN/STUDENT điều hướng đúng; sai mật khẩu; khóa tài khoản giữa phiên → về Login; tạo/sửa/tìm SV thấy trong MySQL. Cập nhật nhãn `BACKEND_INTEGRATED` | ⏳ chờ Backend chạy |
| P0 | **M3. Card Session cho Đầu đọc ảo:** `virtual-readers`, mở phiên / đọc trạng thái / đóng phiên | Backend (đã có, đã chạy với Simulator thật); D6 | `network/ApiService`; `network/dto/{CardSessionResponse, ChipStatusResponse, VirtualReaderResponse, OpenCardSessionRequest}`; `repository/remote/RemoteCardSessionRepository` (mới); `viewmodel/ReaderDeviceViewModel`; `ui/admin/card/ReaderFragment`; cờ `smartlib.remoteCardSession` | Insert → POST (giữ `sessionId`), hiển thị 4 trường từ `ChipStatusResponse`; Eject → DELETE; xử lý BUSY/NOT_PRESENT/SESSION_NOT_FOUND/hết hạn idle; Mock HTTP test với JSON thật trong tài liệu Backend; Demo mode vẫn chạy | ✅ |
| P1 | **M4. Metadata thẻ (MySQL, không cần Simulator)** | Backend (đã có) | `RemoteCardRepository` (chỉ đọc), `CardListFragment`, `PatronDetailFragment` (phần thẻ), `MyCardFragment` (metadata), DTO `CardResponse` | Danh sách / chi tiết / thẻ của SV / lịch sử thao tác lấy từ `/cards*`; tách `appletState`/`managementStatus`/`issuanceStatus`; có test MockWebServer | ✅ |
| P1 | **M5. Quản lý tài khoản (A04)** | D10 | Màn mới `ui/admin/user/*`, `nav_graph.xml`, `RemoteUserRepository` | Tạo tài khoản STUDENT liên kết hồ sơ (xử lý 409 `STUDENT_ALREADY_LINKED`, `USERNAME_ALREADY_EXISTS`); khóa/mở (422 `CANNOT_CHANGE_OWN_STATUS`); có test | ⏳ chờ D10 |
| P1 | **M6. Vệ sinh bảo mật UI:** bỏ hint PIN/PUK demo ở chế độ Remote; sửa các chỗ gọi `user()` không kiểm null (T5) | D12 | `PinSheet`, `WizardFragment`, `PukFragment`, `RenewFragment`, `ProfileFragment`, `StudentHomeFragment`, `AdminHomeFragment` | Không còn PIN/PUK demo hiển thị ở Remote; khôi phục tiến trình không crash (test thủ công bằng `adb shell am kill`) | ✅ |
| P1 | **M7. VERIFY_PIN + GET_INFO qua card-session** | Backend triển khai plan §5; M3 | `ApiService`, `ReaderDeviceViewModel`, `PinSheet`, `ReaderFragment.secured()`, `BaseViewModel.verifyPin` | Không còn pinToken; 422 hiển thị số lần còn lại; 409 báo bị khóa; GET_INFO chạy trên cùng phiên | ⏳ chờ Backend |
| P1 | **M8. ISSUE_CARD thật** | Backend `POST /cards/issue`; D3–D5; M3 | `IssueCardFragment`, `CardViewModel`, DTO issue | Bỏ `genPuk`; gửi `idempotencyKey`; hiển thị PUK một lần + bước xác nhận; xử lý 202 UNKNOWN → đối soát | ⏳ chờ Backend + quyết định |
| P2 | **M9. Chất lượng:** chạy lint khi đủ RAM, Espresso cho Login/Patron, đưa APDU Contract vào `docs/` | RAM; người dùng đồng ý thêm file | `app/src/androidTest`, `docs/apdu/` | Lint có báo cáo; ít nhất 3 UI test chạy pass trên emulator | ✅ (tùy máy) |
| P2 | **M10. Mượn/Trả/Ví/Gia hạn thật** | **Applet** INS 34/40/42/44/50/52/54 + Backend API | `BorrowFragment`, `ReturnFragment`, `FinanceFragment`, `RenewFragment`, các repository liên quan | Theo spec, có `idempotencyKey` và xử lý UNKNOWN | ⏳ chờ Applet |

Không đề xuất làm lại màn hình đã có; mọi việc trên đều là thay nguồn dữ liệu mock bằng REST.

---

## 15. Files/Classes Relevant to Next Work

| Việc | File/Class |
|---|---|
| Khuôn tích hợp REST | `repository/remote/RemoteCalls`, `RemoteStudentRepository`, `network/ApiEnvelope`, `network/ApiService`, `repository/RepositoryProvider`, `network/ApiConfig`, `app/build.gradle.kts` (cờ `smartlib.*`) |
| Test mẫu | `app/src/test/.../repository/remote/{BackendJson, Await, RemoteStudentRepositoryTest}` |
| Auth/phiên | `network/{CredentialStore, BasicAuthInterceptor, ApiClient}`, `utils/SessionManager`, `MainActivity` (`onSessionExpired`, `REAL_DATA`, `sim_banner`), `navigation/RoleGuard` |
| Card Reader | `viewmodel/ReaderDeviceViewModel`, `ui/admin/card/ReaderFragment`, `ui/components/{CardPicker, PinSheet, PinPadView}`, `repository/CardRepository`, `repository/mock/MockCardRepository`, `model/{SmartCard, CardStatus, CardProtectedData}` |
| Phát hành/PIN/PUK | `ui/admin/card/{IssueCardFragment, ChangePinFragment, PukFragment, RenewFragment}`, `ui/admin/WizardFragment`, `viewmodel/{CardViewModel, BaseViewModel}` |
| Metadata thẻ | `ui/admin/card/{CardListFragment, CardDetailFragment}`, `ui/admin/reader/PatronDetailFragment`, `ui/student/card/MyCardFragment` |
| Mock (giữ làm Chế độ Demo) | `demo/{MockBackend, DemoDataStore, DemoSeeder, LibraryRules}`, `repository/mock/*` |
| Backend tham chiếu (chỉ đọc) | `cardgateway/controller/CardSessionController`, `cardgateway/dto/*`, `card/controller/CardController`, `card/dto/CardResponse`, `exception/ErrorCode`, `CARD_GATEWAY_INTEGRATION_PLAN.md` §4–5 |

---

### HANDOFF FOR SYSTEM ARCHITECT

**Android đã thực sự hoàn thành:**
- Phase 1 ở mức **code + Mock HTTP test** (UNIT_TESTED):
  - HTTP Basic qua `GET /api/v1/auth/me`; role lấy từ Backend.
  - `GET /api/v1/students/me`; `GET/POST /api/v1/students`; `GET/PATCH /api/v1/students/{id}`.
  - Envelope `{data,page,error}` + `fieldErrors`; xử lý 400/401/403/404/409/5xx/mạng.
  - Credentials chỉ giữ trong RAM; cleartext chỉ ở bản debug.
- Build debug thành công; 39/39 unit test pass.
- UI 40 destination đã đủ cho mọi luồng, trừ U10, A04, C05.

**Vẫn mock:** 32/40 màn — Card Reader, phát hành thẻ, PIN/PUK, gia hạn, hồ sơ/ảnh thẻ, sách, mượn/trả, ví, giao dịch, đối soát. Các màn này có banner "CHẾ ĐỘ MÔ PHỎNG".

**Đã tích hợp bao nhiêu Backend API:** **0 endpoint được xác minh với Backend đang chạy.**
- 6/16 endpoint đã code và test bằng MockWebServer.
- 10 endpoint Backend đã có nhưng Android chưa dùng: users ×2, cards ×4, virtual-readers, card-sessions ×3.

**Blocker lớn nhất:**
1. Chưa có môi trường chạy thật: Backend chưa chạy trên máy dev, chưa có tài khoản test, emulator offline.
2. Backend chưa có verify-pin/profile/issue.
3. Applet chưa có 8 INS: RENEW, BORROW, RETURN, GET_BORROWED, GET_HISTORY, TOPUP, PAY_FINE, GET_BALANCE.
4. Toàn bộ code Android chưa commit.

**Cần Backend/Applet cung cấp ngay:**
- **Backend:** chạy dịch vụ; bàn giao 2 tài khoản test (ADMIN, STUDENT) ngoài repo; triển khai `verify-pin` + `profile` trên card-session; chốt DTO/ErrorCode cho phát hành thẻ.
- **Applet:** chạy bộ vector VERIFY_PIN/GET_INFO/ISSUE trên JCIDE; đưa ra lộ trình cho 8 INS còn thiếu.

**Ba nhiệm vụ ưu tiên tiếp theo:**
1. Commit + push trên nhánh tính năng, rồi xác minh Phase 1 với Backend thật trên emulator.
2. Tích hợp `virtual-readers` + `card-sessions` vào `ReaderDeviceViewModel`/`ReaderFragment` (Backend đã sẵn sàng và đã chạy với Simulator thật).
3. Tích hợp metadata thẻ `/cards*` + `/students/{id}/cards`.

**Cần Project Lead phê duyệt:**
- D1: commit/tạo nhánh.
- OD-04: tên ErrorCode.
- OD-07: Backend sinh CardID.
- O-4: PUK hiển thị một lần.
- O-1: ngày sinh khi phát hành thẻ.
- Body `POST /card-sessions`.
- U10: cách SV đổi PIN.
- CC-11: endpoint Renew.
- Thêm màn A04.
- Bỏ hint PIN/PUK demo.
