# ANDROID SCREEN & FLOW MAP — SMART LIBRARY

> **Cập nhật:** 02/12/2026 · **Nguồn:** `app/src/main/res/navigation/nav_graph.xml`, `res/menu/menu_admin.xml`, `res/menu/menu_student.xml`, các Fragment trong `app/src/main/java/com/smartlibrary/app/ui/`.
> **CURRENT** = luồng có trong code (đều chạy trên mock). **TARGET** = luồng theo Master Spec §9 khi có Backend/Applet.
> Khi sửa navigation, cập nhật tài liệu này và `ANDROID_IMPLEMENTATION_STATUS.md`.

## 0. Tổng quan

- 1 Activity: `MainActivity` (`res/layout/activity_main.xml`: NavHost + 2 BottomNavigationView).
- 40 destination, 39 lớp Fragment (`ProfileFragment` dùng cho `studentProfile` và `adminProfile`).
- Layout dùng chung: `fragment_list.xml` (danh sách + tìm kiếm + chip lọc qua `ui/components/ListScreen`), `fragment_scroll.xml` (màn chi tiết/biểu mẫu dựng động), `fragment_wizard.xml` (wizard nhiều bước qua `ui/components/Wizard`). Màn đặc thù có layout riêng: `fragment_login`, `fragment_splash`, `fragment_student_home`, `fragment_admin_home`, `fragment_explore`, `fragment_book_detail`, `fragment_reader` (+ `res/xml/scene_reader.xml` MotionLayout).
- Không có deep link, không Safe Args. Tham số truyền qua Bundle: `id`, `card`, `loan`, `filter`, `mode`, `tab`…
- Guard: `access` = `PUBLIC | USER | ADMIN | ANY`, kiểm tra trong `MainActivity.onDestination()` → `RoleGuard.canAccess()`.
- Trạng thái chung: Loading (`StateView`/`busyOverlay`), Empty (`StateView` trong `ListScreen`), Error (`StateView`/note đỏ/snackbar), Success (toast tối `BaseFragment.toast`, màn biên lai `WizardFragment.done`).

## 1. Danh sách màn hình

| Screen ID | Fragment | Layout | Actor | Đầu vào (args) | Đầu ra / điều hướng tới | Dữ liệu (CURRENT → TARGET API) | Trạng thái |
|---|---|---|---|---|---|---|---|
| splash | `ui/auth/SplashFragment` | fragment_splash | PUBLIC | — | login | — | Implemented |
| login | `ui/auth/LoginFragment` | fragment_login | PUBLIC | — | studentHome / adminHome (theo role Backend) | `GET /api/v1/auth/me` (Basic) | **IMPLEMENTED — UNVERIFIED REAL BACKEND** (Demo: mock + chọn vai trò) |
| studentHome | `ui/student/dashboard/StudentHomeFragment` | fragment_student_home | USER | — | myCard, wallet, myLoans, loanDetail, explore, bookDetail | Mock → `/students/me`, `/students/me/loans`, `/books` | MOCK |
| explore | `ui/student/catalog/ExploreFragment` | fragment_explore | USER | — | bookDetail | `BookRepository.list` → `GET /books` | MOCK (Remote sẵn) |
| bookDetail | `ui/student/catalog/BookDetailFragment` | fragment_book_detail | ANY | `id` | explore | `GET /books/{id}` | MOCK (Remote sẵn) |
| myLoans | `ui/student/loans/MyLoansFragment` | fragment_scroll | USER | — | loanDetail, loanHistory | `/students/me/loans` | MOCK |
| loanHistory | `ui/student/loans/LoanHistoryFragment` | fragment_list | USER | — | loanDetail | `/students/me/loans?…` | MOCK |
| myCard | `ui/student/card/MyCardFragment` | fragment_scroll | USER | — | wallet | `/students/me` + thẻ (PROPOSED `/students/me/card`) | MOCK |
| wallet | `ui/student/card/WalletFragment` | fragment_scroll | USER | — | txDetail | `/students/me/wallet`, `/students/me/transactions` | MOCK |
| studentProfile | `ui/common/ProfileFragment` | fragment_scroll | USER | — | myCard, wallet, loanHistory, settings, (logout→login) | `GET /api/v1/students/me` | **IMPLEMENTED — UNVERIFIED REAL BACKEND** |
| loanDetail | `ui/common/LoanDetailFragment` | fragment_scroll | ANY | `id` | bookDetail, loanHistory (SV); returnBook, cardDetail (Admin) | `GET /loans/{id}` | MOCK |
| txDetail | `ui/common/TxDetailFragment` | fragment_scroll | ANY | `id` | cardDetail, recon (Admin) | `GET /transactions/{id}` | MOCK |
| settings | `ui/common/SettingsFragment` | fragment_scroll | ANY | — | — | Công cụ demo | MOCK (công cụ) |
| adminHome | `ui/admin/dashboard/AdminHomeFragment` | fragment_admin_home | ADMIN | — | reader, borrow, returnBook, finance, issueCard, patrons, books, recon, reconDetail, txList, txDetail, cardDetail, activeLoans, notifications | PROPOSED `/dashboard/stats`, `/notices` | MOCK |
| reader | `ui/admin/card/ReaderFragment` | fragment_reader | ADMIN | — | Remote: không điều hướng đi (chỉ Insert/Eject/Đọc lại) · Demo: issueCard, borrow, returnBook, finance, cardDetail, puk, recon | `GET /api/v1/virtual-readers`, `POST/DELETE /api/v1/card-sessions`, `GET .../{id}/status` | **IMPLEMENTED — UNVERIFIED REAL BACKEND** (Remote, M1) · MOCK (Demo) |
| borrow | `ui/admin/loan/BorrowFragment` | fragment_wizard | ADMIN | `card`? | (biên lai) | `/loans/precheck`, `/verify-pin`, `/loans/borrow` | MOCK |
| adminMore | `ui/admin/dashboard/AdminMoreFragment` | fragment_scroll | ADMIN | — | cards, issueCard, patrons, books, activeLoans, returnBook, finOverview, finance, txList, recon, notifications, adminProfile, settings, (logout) | — | Implemented (menu) |
| returnBook | `ui/admin/loan/ReturnFragment` | fragment_wizard | ADMIN | `card`?, `loan`? | (biên lai) | `/loans/{id}/return` | MOCK |
| activeLoans | `ui/admin/loan/ActiveLoansFragment` | fragment_list | ADMIN | `filter`? | loanDetail | `GET /loans` | MOCK |
| finance | `ui/admin/wallet/FinanceFragment` | fragment_wizard | ADMIN | `card`?, `mode`? | (biên lai) | `/wallet/topups`, `/wallet/fine-payments` | MOCK |
| finOverview | `ui/admin/wallet/FinOverviewFragment` | fragment_scroll | ADMIN | — | — | PROPOSED stats | MOCK |
| cards | `ui/admin/card/CardListFragment` | fragment_list | ADMIN | `filter`? | cardDetail | `GET /cards` | MOCK |
| cardDetail | `ui/admin/card/CardDetailFragment` | fragment_scroll | ADMIN | `id` | cardEdit, changePin, puk, renew, borrow, returnBook, finance, patronDetail, txDetail, recon, issueCard | `GET /cards/{id}`, `/revoke`, `profile` | MOCK |
| cardEdit | `ui/admin/card/CardEditFragment` | fragment_scroll | ADMIN | `id`, `mode`(profile/photo) | back | `PATCH .../profile`, `PUT .../photo` | MOCK (Demo) · Remote → `remoteCardProfile`/`remoteCardPhoto` (replace) |
| remoteIssueCard | `ui/admin/card/RemoteIssueCardFragment` | fragment_wizard | ADMIN | `id` (student) | reader (Mở Đầu đọc) | `GET /students/{id}`; `POST /cards/issue`; `POST /cards/operations/{id}/reconcile` (M2 v1.0). 6 bước: Sinh viên → Đầu đọc & thẻ trắng (+ hạn thẻ) → PIN sinh viên → PUK của thủ thư (FLAG_SECURE, xác nhận đã lưu) → Xác nhận → Kết quả (thành công / gửi lại yêu cầu cũ / UNKNOWN + đối soát / chưa xác minh / thất bại). Vào lại khi sinh viên có lần phát hành chưa kết thúc → thẳng tới Kết quả |
| issueCard | `ui/admin/card/IssueCardFragment` | fragment_wizard | ADMIN | `reader`?, `card`? | (biên lai) | `/cards/issue` | MOCK |
| changePin | `ui/admin/card/ChangePinFragment` | fragment_wizard | ADMIN | `id` | Remote → `remoteChangePin` (replace); Demo: (hoàn tất) / puk | Demo: mock | MOCK (Demo) |
| remoteChangePin | `ui/admin/card/RemoteChangePinFragment` | fragment_scroll | ADMIN | — (phiên hiện tại của Đầu đọc) | back (về Đầu đọc) | `GET /card-sessions/{id}/status` (kiểm phiên) → `POST /card-sessions/{id}/change-pin` | **IMPLEMENTED — MOCK TESTED (M3-PIN-D1)**; FLAG_SECURE |
| remoteUnblock | `ui/admin/card/RemoteUnblockFragment` | fragment_scroll | ADMIN | — (phiên hiện tại) | back (Đầu đọc) | `GET .../status` → `POST /card-sessions/{id}/unblock` | **IMPLEMENTED — MOCK TESTED (M3 FINAL)**; FLAG_SECURE |
| remoteCardProfile | `ui/admin/card/RemoteCardProfileFragment` | fragment_scroll | ADMIN | — (phiên đã VERIFY_PIN) | back (Đầu đọc) | `GET .../status` → `PATCH /card-sessions/{id}/profile` → GET_INFO | **IMPLEMENTED — MOCK TESTED (M3 FINAL)**; FLAG_SECURE |
| remoteCardPhoto | `ui/admin/card/RemoteCardPhotoFragment` | fragment_scroll | ADMIN | — (phiên đã VERIFY_PIN) | back (Đầu đọc) | `GET /card-sessions/{id}/photo`; `GET .../status` → `PUT .../photo` → GET đọc lại | **IMPLEMENTED — MOCK TESTED (M3 FINAL)**; FLAG_SECURE |
| puk | `ui/admin/card/PukFragment` | fragment_wizard | ADMIN | `id` | Remote → `remoteUnblock` (replace); Demo: (hoàn tất) | Demo: mock | MOCK (Demo) |
| renew | `ui/admin/card/RenewFragment` | fragment_wizard | ADMIN | `id` | (hoàn tất) | `.../renew` (chưa chốt) | MOCK |
| patrons | `ui/admin/reader/PatronListFragment` | fragment_list | ADMIN | — | patronDetail, patronForm | `GET /api/v1/students` (keyword, hasAccount, page, size) | **IMPLEMENTED — UNVERIFIED REAL BACKEND** |
| patronDetail | `ui/admin/reader/PatronDetailFragment` | fragment_scroll | ADMIN | `id` | patronForm, studentAccount (khi chưa có tài khoản), remoteIssueCard (Demo thêm: cardDetail, issueCard, loanDetail) | `GET /api/v1/students/{id}` | **REAL BACKEND INTEGRATED** (hồ sơ, E2E 03–04/12); Thẻ/Mượn ẩn ở Remote |
| patronForm | `ui/admin/reader/PatronFormFragment` | fragment_scroll | ADMIN | `id`? | back | `POST /api/v1/students`, `PATCH /api/v1/students/{id}` | **IMPLEMENTED — UNVERIFIED REAL BACKEND** |
| studentAccount | `ui/admin/reader/StudentAccountFragment` | fragment_scroll | ADMIN | `id` (studentId) | back | `GET /api/v1/students/{id}`, `POST /api/v1/users` | **REAL BACKEND INTEGRATED — E2E (M2C 04/12)**; FLAG_SECURE |
| books | `ui/admin/book/BookListFragment` | fragment_list | ADMIN | — | adminBookDetail, bookForm | `GET /books` | MOCK (Remote sẵn) |
| adminBookDetail | `ui/admin/book/AdminBookDetailFragment` | fragment_scroll | ADMIN | `id` | bookForm, copies | `GET /books/{id}` | MOCK (Remote sẵn) |
| bookForm | `ui/admin/book/BookFormFragment` | fragment_scroll | ADMIN | `id`? | back | `POST/PATCH /books` | MOCK (Remote sẵn) |
| copies | `ui/admin/book/CopyListFragment` | fragment_list | ADMIN | `id` (book) | bottom sheet sửa bản sao | `/books/{id}/copies`, `/book-copies` | MOCK (Remote sẵn) |
| txList | `ui/admin/transaction/TxListFragment` | fragment_list | ADMIN | `filter`? | txDetail | `GET /transactions` | MOCK |
| recon | `ui/admin/reconciliation/ReconListFragment` | fragment_list | ADMIN | — | reconDetail | `GET /reconciliation/issues` | MOCK |
| reconDetail | `ui/admin/reconciliation/ReconDetailFragment` | fragment_scroll | ADMIN | `id` | cardDetail | `/reconciliation/...` | MOCK |
| notifications | `ui/admin/dashboard/NotificationsFragment` | fragment_list | ADMIN | — | cardDetail, reconDetail | PROPOSED `/notices` | MOCK |
| adminProfile | `ui/common/ProfileFragment` | fragment_scroll | ADMIN | — | settings, (logout) | dữ liệu phiên từ `/auth/me` | IMPLEMENTED — UNVERIFIED REAL BACKEND |

Các args đánh `?` là tùy chọn (được truyền khi đi từ Reader/CardDetail/LoanDetail để chọn sẵn thẻ/lượt mượn). Tên args cụ thể đọc trong từng Fragment qua `BaseFragment.arg(...)`.

**Màn hình trùng lặp / dùng chung:**
- `ProfileFragment` phục vụ 2 vai trò (nội dung phân nhánh theo `SessionManager.isAdmin()`).
- `BookDetailFragment` (SV) và `AdminBookDetailFragment` (Admin) cùng hiển thị chi tiết sách — hai lớp khác nhau.
- `LoanDetailFragment`, `TxDetailFragment` dùng chung, nút thao tác chỉ hiện cho Admin.
- `FinanceFragment` gộp 2 chức năng Nạp tiền và Thanh toán phạt (chọn chế độ ở bước 1).
- `CardEditFragment` gộp Sửa hồ sơ và Cập nhật ảnh (`mode`).

---

## 2. Student Navigation (CURRENT)

```mermaid
flowchart LR
  splash --> login
  login -->|role USER| studentHome
  subgraph BottomNav_Student
    studentHome
    explore
    myLoans
    myCard
    studentProfile
  end
  studentHome --> myCard & myLoans & wallet & loanDetail & explore & bookDetail
  explore --> bookDetail
  myLoans --> loanDetail
  myLoans --> loanHistory
  loanHistory --> loanDetail
  loanDetail --> bookDetail
  myCard --> wallet
  wallet --> txDetail
  studentProfile --> myCard & wallet & loanHistory & settings
  studentProfile -->|Đăng xuất| login
```

**Thiếu so với TARGET:** màn Đổi PIN của sinh viên (U10), màn Thông báo cho sinh viên.

## 3. Admin Navigation (CURRENT)

```mermaid
flowchart LR
  login -->|role ADMIN| adminHome
  subgraph BottomNav_Admin
    adminHome
    reader
    borrow
    adminMore
  end
  adminHome --> reader & borrow & returnBook & finance & issueCard & patrons & books & recon & txList & activeLoans & notifications
  adminMore --> cards & issueCard & patrons & books & activeLoans & returnBook & finOverview & finance & txList & recon & notifications & adminProfile & settings
  cards --> cardDetail
  cardDetail --> cardEdit & changePin & puk & renew & borrow & returnBook & finance & patronDetail & txDetail & recon
  patrons --> patronDetail & patronForm
  patronDetail --> cardDetail & issueCard
  books --> adminBookDetail & bookForm
  adminBookDetail --> copies & bookForm
  activeLoans --> loanDetail
  loanDetail --> returnBook & cardDetail
  txList --> txDetail
  txDetail --> cardDetail & recon
  recon --> reconDetail
  adminMore -->|Đăng xuất| login
```

**Thiếu so với TARGET:** quản lý tài khoản users/khóa tài khoản (A04), xem ảnh từ thẻ (C05), danh sách card operations.

## 4. Card Reader Flow

### 4.0 CURRENT — Remote Card Session (M1, `smartlib.remoteCardSession=true`)

```mermaid
stateDiagram-v2
  [*] --> EMPTY: GET /virtual-readers
  EMPTY --> CONNECTING: Cắm thẻ · mở phiên → POST /card-sessions {readerName}
  CONNECTING --> CONNECTED: 201 (lưu sessionId)
  CONNECTING --> ERROR: 409 BUSY / NOT_PRESENT · 404 READER_NOT_FOUND · 503 · 504/502 · mạng
  CONNECTING --> REMOVED: Rút trong lúc chờ (phiên trả muộn bị DELETE)
  CONNECTED --> CONNECTED: Đọc lại trạng thái → GET .../status
  CONNECTED --> ERROR: 404 SESSION_NOT_FOUND (hết hạn 2 phút) · 409 MISMATCH · 5xx thẻ · 401/403
  CONNECTED --> REMOVING: Rút thẻ → DELETE .../{id}
  REMOVING --> REMOVED: 204 / 404 / mạng (cảnh báo)
  ERROR --> CONNECTING: Thử lại
  ERROR --> EMPTY: Chọn đầu đọc
  REMOVED --> CONNECTING: Cắm thẻ lại
```

- `ReaderDeviceViewModel` (Activity-scoped) → `CardSessionLifecycle` → `RemoteCardSessionRepository`. Một phiên + một request tại một thời điểm; không polling/retry tự động.
- CONNECTED: khối "JAVA CARD · GET_STATUS" (CardUID, Applet State, PIN tries, PUK tries) + "BACKEND · MYSQL" (cardId, studentId, readAt, phiên, đầu đọc, hạn idle) + khung khóa: dữ liệu bảo vệ chỉ sau VERIFY_PIN (Backend chưa có → không có nút PIN). Không có nút Mượn/Trả/Nạp/Phát hành (các luồng đó còn mock).
- Đăng xuất: `device().reset()` gửi DELETE **trước** khi xóa credentials. 401 toàn cục: bỏ phiên cục bộ. Huỷ Activity: DELETE best-effort.
- Banner "CHẾ ĐỘ MÔ PHỎNG" ẩn ở `reader` khi Remote.

### 4.1 CURRENT — Chế độ Demo (mock — `ReaderFragment` + `ReaderDeviceViewModel`)

```mermaid
stateDiagram-v2
  [*] --> EMPTY
  EMPTY --> PLACING: chọn thẻ ảo (CardPicker)
  PLACING --> INSERTING: 380ms
  INSERTING --> CONNECTING
  CONNECTING --> CONNECTED: readInserted OK
  CONNECTING --> ERROR: NO_RESPONSE
  ERROR --> CONNECTING: Thử lại
  CONNECTED --> CONNECTED: PIN đúng → readProtected → hiển thị dữ liệu bảo vệ
  CONNECTED --> REMOVING: Rút thẻ
  REMOVING --> REMOVED
  REMOVED --> EMPTY
```

- CONNECTED + chưa PIN: khối "JAVA CARD · GET_STATUS" (CardID, vòng đời, PIN còn, PUK còn) + "BACKEND · MYSQL" (tên, MSSV) + khung khóa "Xác thực PIN để xem dữ liệu trên thẻ" (`ReaderFragment.status()/locked()`).
- Thẻ trắng → nút Phát hành; PIN khóa → lối sang `puk`; lệch counter → `recon`.
- Sau PIN: khối "TRÊN THẺ · ĐỌC SAU XÁC THỰC PIN" (`secured()`), tự khóa lại khi rút thẻ hoặc counter thay đổi.

### 4.2 TARGET (Master Spec §9.2)

```mermaid
sequenceDiagram
  participant A as Android Reader
  participant BE as Spring Boot
  participant G as CardGateway/Simulator
  A->>BE: POST /card-sessions {cardId, readerKey}
  BE->>G: SELECT AID + GET_STATUS
  BE-->>A: sessionId, cardUid, state, tries (+ tên/MSSV từ MySQL)
  A->>BE: POST /card-sessions/{id}/verify-pin {pin}
  BE->>G: VERIFY_PIN
  BE-->>A: {verified} | 63Cx | 6983
  A->>BE: GET /card-sessions/{id}/profile | /borrowed | /history | /balance
  A->>BE: DELETE /card-sessions/{id}
```

**Khoảng cách:** Remote (M1) đã có `sessionId` + GET_STATUS; body mở phiên theo Backend `{readerName?, cardId?}` (không phải `{cardId, readerKey}`). Còn thiếu: verify-pin, profile (Backend chưa có); `/borrowed`, `/history`, `/balance` phụ thuộc INS 44/46/54 chưa có. Demo vẫn dùng pinToken mock.

## 5. Borrow / Return Flow

### 5.1 CURRENT

```mermaid
flowchart TD
  B0[Borrow: Chọn thẻ] --> B1[Chọn bản sao]
  B1 --> B2{Kiểm tra điều kiện\n6 tiêu chí}
  B2 -->|không đạt| B2x[Chặn, nêu lý do]
  B2 -->|đạt| B3[Nhập PIN]
  B3 -->|sai| B3e[Còn n lần] --> B3
  B3 -->|khóa| BX[Màn blocked → PUK]
  B3 -->|đúng| B4[Xác nhận]
  B4 --> B5{Kết quả}
  B5 -->|OK| B6[Biên lai]
  B5 -->|UNKNOWN_RESULT| B6u[Biên lai chờ đối soát]
  B5 -->|AUTH_REQUIRED| B3

  R0[Return: Chọn thẻ] --> R1[Chọn sách đang mượn] --> R2[Thông tin quá hạn] --> R3[Chi tiết phí phạt] --> R4[Nhập PIN] --> R5[Xác nhận] --> R6[Biên lai / chờ đối soát]
```

Back: nút back của Wizard lùi 1 bước (`BorrowFragment.onBack`, `ReturnFragment.onBack`); ở bước biên lai chỉ có đóng.

### 5.2 TARGET (Master Spec §9.4–9.5)

`POST /loans/precheck` → `verify-pin` (session) → `POST /loans/borrow {sessionId, studentId, bookCopyId, idempotencyKey}` → receipt 37B → nếu timeout: `UNKNOWN`, **không retry**, đối soát. Return tương tự với `POST /loans/{id}/return`. Phụ thuộc Applet BORROW/RETURN (chưa có).

## 6. PIN / PUK Flow

```mermaid
flowchart TD
  P0[Nhập PIN 4–6 số] --> P1{Applet}
  P1 -->|đúng| OK[Phiên PIN mở → thao tác]
  P1 -->|sai, còn x| P0
  P1 -->|sai lần 3| BL[PIN_BLOCKED]
  BL --> U0[PukFragment: nhập PUK 8 số]
  U0 -->|đúng| U1[Nhập PIN mới ×2] --> U2[Mở khóa xong, PUK 5/5]
  U0 -->|sai, còn y| U0
  U0 -->|sai lần 5| DX[CARD_CANCELLED / DESTROYED]
  RN[RenewFragment: chọn hạn mới] --> RP[Nhập PUK 8 số] --> RC[Xác nhận] --> RD[Hạn mới, PUK 5/5]
  RP -->|sai lần 5| DX
  OK -->|BORROW/RETURN/TOPUP/PAY_FINE thành công| END[Phiên PIN kết thúc → lần sau nhập lại]
```

CURRENT khác TARGET: mở khóa tách bước verify PUK (Applet không có lệnh này); PIN "phiên" là token 1 lần do mock cấp (TTL 2 phút) thay vì phiên trên Applet.

## 7. Bản đồ 21 user flow (onboarding prompt §9)

| Flow | Actor | Entry | Màn hình theo thứ tự | Input | Validation | API (TARGET) | Loading | Success | Error / nhánh | Back | Status | Files |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| F01 Login → Student Home | SV | splash | splash → login → studentHome | tên đăng nhập, mật khẩu (Remote không chọn vai trò) | không rỗng | `GET /api/v1/auth/me` (Basic) → `GET /students/me` (họ tên) | nút loading | vào Home theo role Backend | 401 INVALID_CREDENTIALS / ACCOUNT_LOCKED / ACCOUNT_DISABLED, NETWORK | thoát app | IMPLEMENTED — UNVERIFIED REAL BACKEND | `LoginFragment`, `AuthViewModel`, `RemoteAuthRepository` |
| F02 Home → Digital Card | SV | studentHome | studentHome → myCard (→ wallet) | — | — | `/students/me`, card | StateView | thẻ + trạng thái + PIN x/3 | thẻ chưa phát hành / khóa | về Home | MOCK | `MyCardFragment`, `StudentViewModel` |
| F03 Current Loans → Loan Details | SV | tab Sách của tôi | myLoans → loanDetail | — | — | `/students/me/loans`, `/loans/{id}` | StateView | danh sách, chi tiết | Empty "chưa mượn" | back stack | MOCK | `MyLoansFragment`, `LoanDetailFragment` |
| F04 Loan History | SV | myLoans/profile | loanHistory → loanDetail | lọc | — | `/students/me/loans?active=false` | StateView | danh sách | Empty | back | MOCK | `LoanHistoryFragment` |
| F05 Wallet/Balance | SV | myCard/profile/home | wallet → txDetail | lọc giao dịch | — | `/students/me/wallet`, `/students/me/transactions` | StateView | số dư/nợ, giao dịch | "Không có giao dịch phù hợp" | back | MOCK | `WalletFragment`, `TxDetailFragment` |
| F06 Student Change PIN | SV | — | — | — | — | `.../change-pin` | — | — | — | — | **NOT FOUND** | — |
| F07 Admin Login → Dashboard | Admin | splash | login → adminHome | tên đăng nhập, mật khẩu | như F01 | `GET /api/v1/auth/me` | có | Dashboard (dữ liệu KPI còn mock + banner mô phỏng) | như F01 | — | IMPLEMENTED — UNVERIFIED REAL BACKEND (login) | `LoginFragment`, `AdminHomeFragment` |
| F08 Student Management | Admin | adminMore/adminHome | patrons → patronDetail / patronForm | Remote: MSSV (4–12 chữ/số), họ tên, ngày sinh dd/MM/yyyy, lớp/khoa, avatar URL | client validate theo ràng buộc Backend; hiển thị `fieldErrors` | `GET/POST /api/v1/students`, `GET/PATCH /api/v1/students/{id}` | StateView + busy | snackbar "Đã lưu", về danh sách (tải lại) | 400 fieldErrors, 409 MSSV trùng, 404, 403, NETWORK | back | IMPLEMENTED — UNVERIFIED REAL BACKEND | `Patron*Fragment`, `PatronViewModel`, `RemoteStudentRepository` |
| F08b Cấp tài khoản STUDENT | Admin | patronDetail (hồ sơ chưa có tài khoản) | studentAccount | tên đăng nhập (gợi ý = MSSV thường), mật khẩu ban đầu ×2; vai trò STUDENT cố định | username 3–80 `[A-Za-z0-9._-]`, mật khẩu 8 ký tự–72 byte, khớp | `POST /api/v1/users` (+ `GET /students/{id}` khi chưa rõ kết quả) | nút "Đang gửi…", ô khoá | "Đã cấp tài khoản" + tên/vai trò/trạng thái/mã → Xong | 409 trùng tên / đã liên kết, 400 fieldErrors, mạng/5xx → kiểm lại hồ sơ (không tự gửi lại) | Đóng (X) | REAL BACKEND INTEGRATED (E2E M2C) | `StudentAccountFragment`, `StudentAccountFlow`, `RemoteUserAccountRepository` |
| F09 Book Management | Admin | adminMore/adminHome | books → adminBookDetail → bookForm / copies | thông tin sách, số bản, kệ, trạng thái bản sao | form | `/books`, `/book-copies` | StateView | toast "Đã lưu" | lỗi validate | back | MOCK (Remote sẵn) | `ui/admin/book/*`, `BookViewModel` |
| F10 Card Reader → Insert | Admin | tab Đầu đọc | reader | Remote: chọn Virtual Reader · Demo: chọn thẻ ảo | — | `GET /virtual-readers`, `POST /card-sessions`, `GET .../status`, `DELETE` | animation CONNECTING | GET_STATUS + cardId/studentId | BUSY, NOT_PRESENT, READER_NOT_FOUND, UNAVAILABLE, SESSION_NOT_FOUND, MISMATCH, 5xx, mạng | rút thẻ (DELETE) | **IMPLEMENTED — UNVERIFIED REAL BACKEND** (Remote) / MOCK (Demo) | `ReaderFragment`, `ReaderDeviceViewModel` |
| F11 Issue Card | Admin | adminHome/adminMore/reader/patronDetail/cardDetail | issueCard 6 bước | SV, thẻ trắng, thời hạn, PIN×2, (PUK tự sinh), ảnh | PIN 4–6, khớp; PUK 8 | `/cards/issue` | busyOverlay | biên lai | thẻ đã phát hành, SV đã có thẻ, UNKNOWN | lùi bước | MOCK | `IssueCardFragment`, `CardViewModel` |
| F12 Verify PIN → Read Profile | Admin | reader / cardDetail | reader → PinSheet → secured; cardDetail → PinSheet | PIN | 4–6 số | `verify-pin`, `GET .../profile` | spinner "CardGateway đang đọc…" | khối dữ liệu bảo vệ | sai/khóa PIN, AUTH_REQUIRED, NO_RESPONSE | đóng sheet | MOCK | `ReaderFragment`, `CardDetailFragment`, `PinSheet` |
| F13 Edit Card Profile / Photo | Admin | cardDetail | cardEdit(profile\|photo) → PinSheet → lưu | họ tên/khoa/khóa; ảnh JPG/PNG ≤ 2MB | tên ≥ 2 ký tự; ảnh ≤ 3.072 B sau nén | `PATCH .../profile`, `PUT .../photo` | spinner nén, step rows | toast | sai định dạng/quá 2MB/không nén được, sai PIN, UNKNOWN | back | MOCK (nén: IMPLEMENTED—UNVERIFIED) | `CardEditFragment`, `PhotoCompressor`, `PhotoViewModel` |
| F14 PIN Blocked → Unblock PUK | Admin | cardDetail/reader/wizard blocked/PinSheet | puk: PUK → PIN mới → xác nhận | PUK 8, PIN mới ×2 | PUK 8 số, PIN 4–6, khớp | `.../unblock` | busyOverlay | hoàn tất | WRONG_PUK (x/5), CARD_CANCELLED | back | MOCK | `PukFragment` |
| F15 Renew Card PUK | Admin | cardDetail | renew: chọn hạn → PUK → dialog → hoàn tất | hạn mới, PUK 8 | hạn mới > hạn hiện tại; PUK 8 số | `.../renew` (chưa chốt) | busyOverlay | hạn mới, PUK 5/5 | hạn không hợp lệ, WRONG_PUK, CARD_CANCELLED, CARD_STATE | bước 2 → bước 1 | MOCK | `RenewFragment` |
| F16 Borrow | Admin | tab Mượn sách / reader / cardDetail | borrow 6 bước | thẻ, bản sao, PIN | eligibility 6 tiêu chí | `/loans/precheck`, `/loans/borrow` | busyOverlay | biên lai | xem §5 | lùi bước | MOCK | `BorrowFragment`, `LoanViewModel` |
| F17 Return | Admin | adminHome/adminMore/reader/cardDetail/loanDetail | returnBook 7 bước | thẻ, lượt mượn, PIN | lượt mượn thuộc thẻ | `/loans/{id}/return` | busyOverlay | biên lai, phạt | sai/khóa PIN, AUTH_REQUIRED, UNKNOWN | lùi bước | MOCK | `ReturnFragment` |
| F18 Top Up | Admin | adminHome/adminMore/reader/cardDetail | finance (Nạp): số tiền → PIN → biên lai | số tiền, PIN | ≥10.000, bội 1.000, ≤5.000.000 sau nạp | `/wallet/topups` | busyOverlay | biên lai | INVALID, sai/khóa PIN, UNKNOWN | lùi bước | MOCK | `FinanceFragment`, `WalletViewModel` |
| F19 Pay Fine | Admin | như F18 | finance (Phạt) | số tiền, PIN | ≤ nợ, ≤ số dư | `/wallet/fine-payments` | busyOverlay | biên lai | INVALID ("cần nạp trước"), PIN, UNKNOWN | lùi bước | MOCK | `FinanceFragment` |
| F20 Reconciliation | Admin | adminHome/adminMore/reader/txDetail/cardDetail | recon → reconDetail → Kiểm tra lại / Chuyển điều tra | — | — | `/reconciliation/issues`, check, resolve | StateView | trạng thái CONFIRMED/STILL_MISMATCH/INVESTIGATING | — | back | MOCK | `ReconListFragment`, `ReconDetailFragment`, `ReconViewModel` |
| F21 Revoke Card | Admin | cardDetail | cardDetail → dialog chọn lý do → xác nhận | lý do | bắt buộc lý do; trạng thái cho phép | `POST /cards/{id}/revoke` | busy | toast "Đã thu hồi thẻ" | CARD_STATE | đóng dialog | MOCK | `CardDetailFragment`, `CardViewModel.revoke` |

## 7b. Thay đổi điều hướng Phase 1

- Không thêm/xóa destination. Login (Remote) điều hướng theo role Backend.
- **Mới:** Backend trả 401 giữa phiên → `SessionManager.expire()` → `MainActivity.onSessionExpired` → `login` (popUpTo nav_graph) + snackbar.
- **Mới:** banner "CHẾ ĐỘ MÔ PHỎNG" (`activity_main.sim_banner`) trên mọi màn khi đăng nhập Remote, trừ `splash, login, patrons, patronDetail, patronForm, studentAccount, studentProfile, adminProfile, settings`.
- `patronDetail` (Remote): không còn lối vào cardDetail/issueCard/loanDetail từ hồ sơ (thay bằng ghi chú "chưa tích hợp").

## 7c. Thay đổi điều hướng M1

- Không thêm/xóa destination. `reader` ở Remote không còn lối sang issueCard/borrow/returnBook/finance/cardDetail/puk/recon (các luồng mock không ghép với thẻ thật).
- `reader` thêm vào danh sách màn ẩn banner mô phỏng khi `smartlib.remoteCardSession=true`.

## 7d. Thay đổi điều hướng M2A (03/12/2026)

- Thêm destination `remoteIssueCard` (arg `id`): `patronDetail` (Remote) → nút "Phát hành thẻ" → wizard 5 bước Sinh viên → Đầu đọc & thẻ trắng (dùng Card Session M1; lối "Mở Đầu đọc" → `reader`) → PIN ban đầu → Xác nhận (khoá, chờ API M2) → Kết quả (PUK một lần; UNKNOWN → `reader`/`recon`).
- `reader` Remote: khối dữ liệu bảo vệ VERIFY_PIN → GET_INFO trong cùng màn (không thêm destination); hiện khoá "chờ API Backend M2".
- Login/Reader: chú thích Chế độ Demo chỉ hiện khi Demo (E2E-02/03).

## 8. Flow còn thiếu / chưa hoàn chỉnh

- **NOT FOUND:** F06 Student Change PIN; quản lý tài khoản users (A04); xem ảnh từ thẻ (C05); màn Thông báo sinh viên.
- **Chưa hoàn chỉnh (so với TARGET):** mọi flow trừ Auth/Students/Reader GET_STATUS dừng ở `MockBackend`; Issue chưa nén ảnh, PUK sinh ở client; Unblock 2 bước; Renew endpoint chưa chốt; không có idempotencyKey; không xử lý 401/403.

### M2A Final (03/12/2026)

- `remoteIssueCard` thêm bước **PUK của thủ thư** (giữa PIN và Xác nhận) và màn Kết quả theo trạng thái `IssueFlow`: SUCCEEDED, RETRY_SAME ("Gửi lại yêu cầu cũ"), UNKNOWN ("Đối soát với thẻ trong đầu đọc" → reader), UNVERIFIED ("Kiểm tra thẻ" / "Bỏ khoá cục bộ" sau khi đọc thấy BLANK), FAILED ("Phát hành lần mới" → bước Đầu đọc, key + PUK mới). Không còn chuyển sang `recon` (mock) khi UNKNOWN.

- **M2B.5 (03/12/2026):** `remoteIssueCard` bước **Xác nhận** gọi `GET /card-sessions/{id}/status` (tự động một lần mỗi phiên, hoặc nút "Kiểm tra phiên"/"Kiểm tra lại") trước khi bật "Phát hành thẻ". Phiên hết hạn/lỗi phiên → nút **"Mở phiên mới"** ngay trong wizard (`POST /card-sessions` trên đầu đọc đã chọn ở bước 2) → tự kiểm BLANK → thủ thư tự bấm Phát hành + hộp thoại xác nhận (không tự gửi). Sai đầu đọc → "Mở Đầu đọc" (`reader`). Navigation không đổi.
