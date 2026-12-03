# SMART LIBRARY — ANDROID FUNCTIONAL & IMPLEMENTATION AUDIT

**Ngày audit:** 02/12/2026 · **Phạm vi:** toàn bộ module `app/` tại `C:\Users\Acer\AndroidStudioProjects\BookLibarary2`
**Phiên bản mã nguồn:** commit `b102336` (main) **cộng các thay đổi chưa commit** của đợt "đồng bộ Claude Design" (Đầu đọc thẻ gated PIN, Gia hạn bằng PUK, nén ảnh ≤ 3.072 B). Báo cáo đánh giá theo working tree hiện tại.
**Phương pháp:** đọc trực tiếp source Java/XML, `nav_graph.xml`, `build.gradle.kts`, `AndroidManifest.xml`. Không chạy trên thiết bị trong lần audit này. Không sửa bất kỳ file mã nguồn nào.

### Quy ước trạng thái

| Nhãn | Ý nghĩa trong báo cáo này |
|---|---|
| **IMPLEMENTED** | Có code nghiệp vụ thực tế chạy được end-to-end **trong app** (không phụ thuộc server) |
| **UI ONLY** | Có giao diện nhưng không có nghiệp vụ / không lưu / chỉ hiển thị toast |
| **MOCK** | Luồng hoàn chỉnh về UI + ViewModel + Repository, nhưng kết quả do `MockBackend` (in‑memory) tạo ra — **chưa gọi REST thật, chưa có Backend/Simulator thật** |
| **PLANNED** | Có dấu vết trong code (interface/endpoint/comment) nhưng chưa triển khai |
| **NOT FOUND** | Không có bằng chứng trong project |
| **UNCLEAR** | Không đủ thông tin để kết luận |

> **Lưu ý quan trọng:** gần như toàn bộ nghiệp vụ của app đang ở trạng thái **MOCK**. Không có Spring Boot Backend, MySQL, CardGateway hay Java Card Simulator nào được kết nối. `ApiConfig.USE_MOCK = true` và chỉ `BookRepository` có bản Retrofit. Không chức năng nào được coi là "đã tích hợp" với hệ thống thật.

---

## 1. Executive Summary

- **Công nghệ:** Java + XML, Single‑Activity, MVVM (ViewModel + LiveData), Navigation Component, ViewBinding, Material Components, Retrofit 2 + Gson (đã khai báo), Glide. Không dùng Kotlin/Compose/WebView.
- **Phạm vi UI:** 40 destination trong `res/navigation/nav_graph.xml` (2 PUBLIC, 7 chỉ Student, 27 chỉ Admin, 4 dùng chung ANY). Đầy đủ màn hình cho cả hai vai trò ADMIN và STUDENT, gồm 7 wizard nghiệp vụ thủ thư, màn Sửa hồ sơ/ảnh thẻ và 1 màn Đầu đọc thẻ ảo.
- **Nghiệp vụ:** toàn bộ quy tắc (PIN 3 lần, PUK 5 lần, tối đa 5 sách, 14 ngày, phạt 2.000đ/ngày, ngưỡng nợ 50.000đ, nạp tối thiểu 10.000đ/tối đa số dư 5.000.000đ, counter thẻ, đối soát) được hiện thực trong **`demo/MockBackend.java` chạy ngay trên điện thoại** — đây là mô phỏng Backend, không phải Backend.
- **Networking:** `network/ApiService.java` khai báo **13 endpoint**. Chỉ **6** endpoint (sách/bản sao) được dùng bởi `repository/remote/RemoteBookRepository.java`, và chỉ khi `USE_MOCK=false`. 7 endpoint còn lại (login, card, verify‑pin, borrow, top‑up, pay‑fine…) **được khai báo nhưng không có repository nào gọi**. Khoảng **30+ thao tác** khác của repository **không có endpoint nào**.
- **Kiến trúc Android ↔ thẻ:** app **không** gửi/parse APDU, **không** NFC, **không** WebSocket. Mọi thao tác thẻ đi qua interface `CardRepository` (vai trò REST client). → **Tuân thủ** về mặt cấu trúc. Có vài điểm lệch về dữ liệu/trách nhiệm (mục 10).
- **Tự kiểm thử:** 1 lớp unit test `LibraryRulesTest` (6 test, chỉ quy tắc nghiệp vụ). Không có instrumented/UI test. Build `assembleDebug` + `testDebugUnitTest` đạt ở lần build gần nhất; các màn mới của đợt đồng bộ design **chưa được chạy trên emulator**.

**Kết luận ngắn:** App đã sẵn sàng làm **demo giao diện + luồng nghiệp vụ mô phỏng** (P0 demo được ngay ở chế độ Demo). Để đạt mục tiêu đồ án (Android → REST → Spring Boot → CardGateway → Java Card), phần còn thiếu chủ yếu là **lớp Remote\*Repository, hợp đồng API, xác thực phiên (JWT) và Backend thật**.

---

## 2. Project Structure & Architecture

### 2.1 Cấu trúc package (`app/src/main/java/com/smartlibrary/app/`)

| Package | Nội dung | Ghi chú |
|---|---|---|
| `MainActivity` | Activity duy nhất, NavHost + 2 BottomNavigation (admin/student), RoleGuard | Single‑Activity |
| `navigation/RoleGuard` | Kiểm tra quyền theo đối số `access` (PUBLIC/ANY/ADMIN/USER) của mỗi destination | |
| `ui/auth` | `SplashFragment`, `LoginFragment` | |
| `ui/student/*` | Dashboard, Catalog (Explore, BookDetail), Loans (MyLoans, LoanHistory), Card (MyCard, Wallet) | |
| `ui/admin/*` | dashboard, card (Reader, CardList, CardDetail, CardEdit, IssueCard, ChangePin, Puk, Renew), loan (Borrow, Return, ActiveLoans), wallet (Finance, FinOverview), reader (Patron\*), book (Book\*, CopyList), transaction (TxList), reconciliation (Recon\*) | |
| `ui/common` | LoanDetail, TxDetail, Profile, Settings (dùng chung 2 vai trò) | |
| `ui/components` | PinPadView, PinSheet, Wizard, Steps, Dialogs, StateView, ListScreen, SmartCardView, … | View tự dựng, không Compose |
| `viewmodel` | 13 ViewModel (`BaseViewModel` + Auth, AdminHome, Book, Card, Loan, Patron, Photo, ReaderDevice, Recon, Student, Transaction, Wallet) | |
| `repository` | 8 interface + `RepositoryProvider` (service locator) | |
| `repository/mock` | 8 `Mock*Repository` + `MockExecutor` (độ trễ giả lập trên Handler) | |
| `repository/remote` | **chỉ** `RemoteBookRepository` | |
| `network` | `ApiClient` (Retrofit), `ApiConfig`, `ApiEnvelope<T>`, `ApiService`, 6 DTO request | |
| `demo` | `MockBackend` (luật nghiệp vụ), `DemoDataStore` (DB in‑memory), `DemoSeeder`, `DemoCredentials`, `Hashing` (SHA‑256), `LibraryRules` | Toàn bộ "backend giả" |
| `model` | 22 model/enum (SmartCard, Reader, Book, BookCopy, Loan, LibraryTransaction, ReconIssue, Result, …) | Model dùng chung cho cả domain và JSON (không tách DTO response) |
| `utils` | SessionManager, Fmt, Ui, Event, PhotoCompressor | |

### 2.2 Luồng dữ liệu hiện tại

```
Fragment ──observe──▶ ViewModel ──▶ RepositoryProvider ──▶ Mock*Repository ──(MockExecutor, delay)──▶ MockBackend ──▶ DemoDataStore (RAM)
                                                    └─(USE_MOCK=false, chỉ Book)──▶ RemoteBookRepository ──Retrofit──▶ http://10.0.2.2:8080/api/...
```

Bằng chứng: `repository/RepositoryProvider.java` — chỉ `books()` kiểm tra `ApiConfig.USE_MOCK`; `auth()`, `cards()`, `loans()`, `wallet()`, `readers()`, `transactions()`, `reconciliation()` **luôn** trả về bản Mock.

### 2.3 Kiến trúc mục tiêu vs hiện tại

| Thành phần mục tiêu | Hiện trạng trong project |
|---|---|
| Android (Java/XML, 2 vai trò) | **Có** |
| REST client tới Spring Boot | **Một phần** — Retrofit đã cấu hình, 13 endpoint khai báo, chỉ Book được nối |
| Spring Boot (auth, business logic) | **NOT FOUND** — được mô phỏng bởi `demo/MockBackend.java` |
| MySQL | **NOT FOUND** — mô phỏng bởi `demo/DemoDataStore.java` (HashMap trong RAM, mất khi tắt app) |
| CardGateway / VirtualCardManager | **NOT FOUND** — chỉ xuất hiện dưới dạng chữ trên UI và comment |
| Java Card Applet / Simulator, APDU | **NOT FOUND** (đúng thiết kế: Android không được chứa) |

---

## 3. Student Functional Checklist

### CURRENT IMPLEMENTATION

| # | Chức năng | Mô tả nghiệp vụ | Màn hình | Trạng thái | API liên quan | Bằng chứng / Ghi chú |
|---|---|---|---|---|---|---|
| [x] | Đăng nhập | Nhập MSSV + mật khẩu, chọn vai trò Sinh viên | `ui/auth/LoginFragment` | **MOCK** | Khai báo `POST api/auth/login` nhưng **không dùng** | `MockAuthRepository` → `MockBackend.login()`; mật khẩu so với `DemoCredentials.DEMO_PASSWORD`. Không có token/JWT |
| [x] | Đăng xuất | Hỏi xác nhận, xóa phiên, về Login | `ui/common/ProfileFragment` | **IMPLEMENTED** (cục bộ) | Không có endpoint logout | `BaseFragment.logout()` → `SessionManager.end()` |
| [x] | Duy trì phiên | Phiên chỉ trong RAM | — | **IMPLEMENTED** (cục bộ, không bền) | — | `utils/SessionManager`: "Không lưu xuống đĩa". Kill app = đăng xuất |
| [x] | Dashboard | Chào, thẻ thu nhỏ, cảnh báo hạn trả gần nhất / quá hạn, sách đang mượn, gợi ý sách | `ui/student/dashboard/StudentHomeFragment` | **MOCK** | Chưa có | Dùng `StudentViewModel` |
| [x] | Thẻ thư viện điện tử | Hiển thị thẻ (SmartCardView), trạng thái, hạn, PIN còn x/3 hoặc "Đã khóa · liên hệ thủ thư" | `ui/student/card/MyCardFragment` | **MOCK** | Chưa có | Ghi rõ "Dữ liệu đồng bộ từ Backend/MySQL, không đọc trực tiếp từ chip". **Không yêu cầu PIN** |
| [x] | Thông tin cá nhân | Hồ sơ + menu Thẻ/Số dư/Lịch sử + cài đặt | `ui/common/ProfileFragment` | **MOCK** (xem) · **UI ONLY** (sửa) | Chưa có | Sinh viên **không** tự sửa hồ sơ được |
| [x] | Tra cứu sách | Tìm theo từ khóa, lọc thể loại | `ui/student/catalog/ExploreFragment` | **MOCK** (có Remote sẵn) | `GET api/books?q=&category=` | Book là module duy nhất có `RemoteBookRepository` |
| [x] | Chi tiết sách | Thông tin, số bản còn | `ui/student/catalog/BookDetailFragment` | **MOCK** | `GET api/books/{id}` | |
| [x] | Danh sách muốn đọc | Lưu/bỏ sách | `BookDetailFragment` | **UI ONLY** | Không có | `static Set<String> WISH` trong RAM, không lưu, không đồng bộ |
| [x] | Sách đang mượn | Danh sách lượt mượn active, nhãn quá hạn/sắp hạn | `ui/student/loans/MyLoansFragment` | **MOCK** | Chưa có | `LoanRepository.loansOfReader(readerId, true)` |
| [x] | Chi tiết lượt mượn | Mã bản sao, ngày mượn/hạn, quá hạn + phạt tạm tính, mã giao dịch | `ui/common/LoanDetailFragment` | **MOCK** | Chưa có | Dùng chung với Admin; admin có thêm nút Trả/Nhắc trả |
| [x] | Lịch sử mượn/trả | Lượt đã trả, phạt đã chốt | `ui/student/loans/LoanHistoryFragment` | **MOCK** | Chưa có | `loansOfReader(readerId, false)` |
| [x] | Số dư & tiền phạt | Số dư, nợ, lọc giao dịch gần đây | `ui/student/card/WalletFragment` | **MOCK** | Chưa có | Ghi chú: nạp/trả phạt thực hiện tại quầy, cần PIN |
| [x] | Chi tiết giao dịch | Trước/sau số dư, nợ, counter | `ui/common/TxDetailFragment` | **MOCK** | Chưa có | |
| [ ] | **Đổi PIN (sinh viên tự đổi)** | — | — | **NOT FOUND** | — | `ChangePinFragment` chỉ có ở Admin (`access=ADMIN`) — đổi PIN tại quầy |
| [~] | Thông báo / cảnh báo | Banner hạn trả/quá hạn trên Dashboard; công tắc "Nhắc hạn trả", "Thông báo sách mới", "Đăng nhập vân tay" | `StudentHomeFragment`, `ProfileFragment` | Banner: **MOCK** · Công tắc: **UI ONLY** | Không có | Công tắc lưu vào `static PREFS` trong RAM; **không có push notification, không có màn Thông báo cho sinh viên** |
| [x] | Cài đặt & Chế độ Demo | Mạng nhanh, đặt lại dữ liệu demo, sơ đồ kiến trúc | `ui/common/SettingsFragment` | **IMPLEMENTED** (công cụ demo) | — | Chỉ phục vụ demo |

### TARGET / PLANNED (không có trong code)

- [ ] Đăng nhập thật qua `POST /api/auth/login` + lưu JWT an toàn (EncryptedSharedPreferences/Keystore) — **PLANNED** (endpoint khai báo, chưa nối).
- [ ] Đổi PIN do sinh viên khởi tạo — **NOT FOUND** (cần quyết định: có cho phép không, vì PIN là của thẻ chứ không phải tài khoản app).
- [ ] Đặt trước sách / gia hạn mượn — **NOT FOUND**.
- [ ] Màn Thông báo cho sinh viên, push FCM — **NOT FOUND**.
- [ ] Đổi mật khẩu tài khoản, quên mật khẩu — **NOT FOUND**.

---

## 4. Admin Functional Checklist

### CURRENT IMPLEMENTATION

| # | Chức năng | Mô tả nghiệp vụ | Màn hình | Trạng thái | API liên quan | Bằng chứng / Ghi chú |
|---|---|---|---|---|---|---|
| [x] | Đăng nhập / đăng xuất | Mã thủ thư + mật khẩu, vai trò Thủ thư | `LoginFragment`, `AdminMoreFragment` | **MOCK** | `POST api/auth/login` (không dùng) | `MockBackend.login()` kiểm tra role khớp |
| [x] | Dashboard quản trị | KPI (thẻ, lượt mượn, quá hạn, nợ, nạp/phạt hôm nay), cảnh báo, thao tác nhanh, giao dịch gần đây | `ui/admin/dashboard/AdminHomeFragment` | **MOCK** | Chưa có | `MockBackend.stats()`, `notices()` |
| [x] | Thông báo thủ thư | Danh sách, đánh dấu đã đọc | `NotificationsFragment` | **MOCK** | Chưa có | `TransactionRepository.notices/markNoticesRead` |
| [x] | Quản lý độc giả | Danh sách + lọc (có thẻ/chưa thẻ), chi tiết, thêm/sửa | `ui/admin/reader/PatronList/Detail/FormFragment` | **MOCK** | Chưa có | `MockBackend.saveReader()`. **Không có xóa độc giả** |
| [x] | Quản lý đầu sách | Danh sách, chi tiết, thêm/sửa, số bản ban đầu | `ui/admin/book/BookList/AdminBookDetail/BookFormFragment` | **MOCK** (Remote sẵn) | `GET/POST/PUT api/books…` | `RemoteBookRepository.save()`. **Không có xóa sách** |
| [x] | Quản lý bản sao | Danh sách bản sao, thêm/sửa kệ & trạng thái | `ui/admin/book/CopyListFragment` | **MOCK** (Remote sẵn) | `GET/POST api/books/{id}/copies` | Khi Remote: mã bản sao "Tự động cấp" do Backend |
| [x] | Danh sách thẻ | Lọc Hoạt động / Khóa PIN / Hết hạn / Thu hồi / Thẻ trắng | `CardListFragment` | **MOCK** | Chưa có | |
| [x] | Chi tiết thẻ | Trạng thái, hạn, PIN/PUK còn lại, số dư/nợ (MySQL), lịch sử, các tác vụ | `CardDetailFragment` | **MOCK** | `GET api/cards/{id}` (không dùng) | Nhãn "Đang hiển thị dữ liệu Backend/MySQL" |
| [x] | Phát hành thẻ | 6 bước: chọn SV → đầu đọc/thẻ/hạn → PIN (2 lần) + PUK tự sinh → ảnh → xem lại → hoàn tất | `IssueCardFragment` | **MOCK** | Chưa có | `MockBackend.issueCard()`. PUK sinh trên **Android** bằng `SecureRandom` (xem mục 10). PIN/PUK xóa khỏi field sau khi ghi |
| [x] | Kiểm tra trạng thái thẻ (GET_STATUS) | CardID, vòng đời, PIN còn, PUK còn + tên/MSSV từ MySQL | `ReaderFragment.status()` | **MOCK** | Chưa có | `ReaderDeviceViewModel.insert()` → `CardRepository.readInserted()` |
| [x] | Xác thực PIN | PinPad/PinSheet, đếm lần sai, khóa khi 0, cấp token dùng 1 lần (TTL 2 phút) | `ui/components/PinSheet`, `PinPadView`, các wizard | **MOCK** | `POST api/cards/{id}/verify-pin` (khai báo, không dùng) | `MockBackend.verifyPin()`, `consumeToken()` |
| [x] | Xem hồ sơ trên thẻ | Đọc dữ liệu bảo vệ sau PIN | `ReaderFragment.secured()`, `CardDetailFragment` ("Đọc từ thẻ") | **MOCK** | Chưa có | `MockBackend.readProtectedData(cardId, token)` |
| [x] | Sửa hồ sơ trên thẻ | Họ tên, khoa, khóa → PIN → ghi | `CardEditFragment` (mode profile) | **MOCK** | Chưa có | `MockBackend.updateProfile()` cần token |
| [x] | Quản lý ảnh thẻ | Chọn JPG/PNG ≤ 2 MB, cắt 3:4, nén JPEG lặp tới ≤ 3.072 B (đo byte thật), PIN → ghi | `CardEditFragment` (mode photo), `utils/PhotoCompressor`, `viewmodel/PhotoViewModel` | Nén ảnh: **IMPLEMENTED** · Ghi thẻ: **MOCK** | Chưa có | Ảnh lưu `filesDir/card_photos/`; chỉ gửi URI + số byte, **không gửi byte ảnh** |
| [x] | Mở khóa PIN bằng PUK | Nhập PUK (verify) → PIN mới → xác nhận; sai 5 lần → hủy thẻ | `PukFragment` | **MOCK** | Chưa có | `verifyPuk()`, `unblockPin()` |
| [x] | Gia hạn thẻ bằng PUK | Chọn hạn mới (+1/+2 năm/đến hết khóa) → PUK 8 số → xác nhận | `RenewFragment` | **MOCK** | Chưa có | `MockBackend.renewCard(cardId, puk, newExpiry)`; không dùng PIN |
| [x] | Đổi PIN tại quầy | PIN cũ → PIN mới → xác nhận | `ChangePinFragment` | **MOCK** | Chưa có | `MockBackend.changePin()` |
| [x] | Thu hồi thẻ | Chọn lý do + xác nhận | `CardDetailFragment` (dialog) | **MOCK** | Chưa có | `MockBackend.revokeCard()` — **không yêu cầu PIN hay PUK** |
| [x] | Mượn sách | 6 bước: thẻ → bản sao → điều kiện → PIN → xác nhận → biên lai | `ui/admin/loan/BorrowFragment` | **MOCK** | `POST api/circulation/borrow` (khai báo, không dùng) | `MockBackend.borrow()` kiểm tra lại eligibility + token |
| [x] | Trả sách | 7 bước: thẻ → sách → quá hạn → phí phạt → PIN → xác nhận → biên lai | `ReturnFragment` | **MOCK** | Chưa có | `quoteReturn()`, `returnBook()`; phạt trừ số dư, phần thiếu ghi nợ |
| [x] | Lượt mượn đang hoạt động | Lọc tất cả / quá hạn / sắp hạn | `ActiveLoansFragment` | **MOCK** | Chưa có | |
| [x] | Nhắc trả | Nút trên chi tiết lượt mượn | `LoanDetailFragment` | **UI ONLY** | — | Chỉ toast "(mô phỏng)" |
| [x] | Nạp tiền | Số tiền → PIN → biên lai | `ui/admin/wallet/FinanceFragment` | **MOCK** | `POST api/wallet/top-up` (khai báo, không dùng) | `LibraryRules.validateTopUp()`; nạp **không** tự trừ nợ |
| [x] | Thanh toán nợ phạt | Số tiền ≤ nợ & ≤ số dư → PIN → biên lai | `FinanceFragment` | **MOCK** | `POST api/wallet/pay-fine` (khai báo, không dùng) | `validateFinePayment()` |
| [x] | Tổng quan tài chính | Tổng số dư/nợ, nạp/phạt | `FinOverviewFragment` | **MOCK** | Chưa có | |
| [x] | Nhật ký giao dịch | Lọc theo nhóm, chi tiết trước/sau, trạng thái SUCCESS/PENDING/FAILED | `TxListFragment`, `TxDetailFragment` | **MOCK** | Chưa có | |
| [x] | Đối soát | Danh sách sự cố (UNKNOWN_RESULT, COUNTER_MISMATCH), kiểm tra lại, chuyển điều tra | `ReconListFragment`, `ReconDetailFragment` | **MOCK** | Chưa có | `MockBackend.recheck()` không tự sửa counter |
| [x] | Card Reader Simulation | Cắm/rút thẻ ảo, kết nối, lỗi không phản hồi, GET_STATUS, PIN → dữ liệu bảo vệ, lối tắt tác vụ | `ReaderFragment`, `ReaderDeviceViewModel`, `res/xml/scene_reader.xml` | **MOCK** | Chưa có | Phiên đầu đọc lưu ở ViewModel phạm vi Activity |
| [x] | Mô phỏng sự cố | Bật "mất phản hồi ở giao dịch ghi kế tiếp" → PENDING + sự cố đối soát | `SettingsFragment` | **IMPLEMENTED** (công cụ demo) | — | Chỉ Admin thấy |
| [x] | Hồ sơ thủ thư, cài đặt quầy | Công tắc âm báo, tự ngắt, in biên lai, khóa phiên 5 phút | `ProfileFragment` (admin) | **UI ONLY** | — | Lưu trong `static PREFS`, **không có tác dụng** nghiệp vụ |

### TARGET / PLANNED (không có trong code)

- [ ] Remote\*Repository cho Auth, Card, Loan, Wallet, Reader, Transaction, Reconciliation — **PLANNED** (comment trong `RepositoryProvider`: "bổ sung các Remote\*Repository khi Backend sẵn sàng").
- [ ] Xóa/ngừng hoạt động độc giả, xóa đầu sách, thanh lý bản sao — **NOT FOUND** (bản sao chỉ đổi trạng thái).
- [ ] Phân quyền nhiều cấp thủ thư (quản trị/nhân viên) — **NOT FOUND**.
- [ ] Báo cáo/xuất thống kê — **NOT FOUND**.
- [ ] In biên lai thật — **NOT FOUND** (chỉ công tắc UI).
- [ ] Khóa phiên khi không thao tác — **NOT FOUND** (chỉ công tắc UI).

---

## 5. User Flows & Navigation

Điều hướng: `res/navigation/nav_graph.xml` (40 destination, mỗi destination có đối số `access`). `MainActivity.onDestination()` gọi `RoleGuard.canAccess()` và chặn truy cập sai vai trò. Bottom nav Student: Trang chủ · Khám phá · Sách của tôi · Thẻ · Hồ sơ. Bottom nav Admin: Tổng quan · Đầu đọc · Mượn sách · Thêm.

> Cột "API cần gọi" là **API mục tiêu đề xuất** (xem mục 7). Hiện tất cả gọi `MockBackend`.

### Flow 1 — Student Login → Home → Digital Card
- **Bắt đầu:** `SplashFragment` → `LoginFragment`.
- **Màn hình:** Login → `StudentHomeFragment` → (thẻ thu nhỏ / tab Thẻ) → `MyCardFragment` → (tùy chọn) `WalletFragment`.
- **Nhập:** MSSV, mật khẩu, chọn vai trò Sinh viên.
- **Điều kiện:** tài khoản tồn tại, mật khẩu đúng, role khớp; RoleGuard `USER`.
- **API cần:** `POST /api/auth/login`, `GET /api/students/me`, `GET /api/students/me/card`.
- **Thành công:** vào Dashboard, xem thẻ (trạng thái, hạn, PIN còn x/3).
- **Lỗi:** sai mật khẩu / sai vai trò → thông báo trên form (`Result.LOGIN`). **Không có** xử lý mất mạng thật, khóa tài khoản, hết hạn phiên.
- **Mức triển khai:** UI 100%, nghiệp vụ **MOCK**.

### Flow 2 — Student → Current Loans → Loan Details → History
- **Màn hình:** `MyLoansFragment` → `LoanDetailFragment` → `LoanHistoryFragment` (từ MyLoans hoặc LoanDetail hoặc Profile).
- **Nhập:** không có (chỉ chọn).
- **Điều kiện:** đã đăng nhập Student; không cần PIN.
- **API cần:** `GET /api/students/me/loans?active=true|false`, `GET /api/loans/{id}`.
- **Thành công:** xem hạn trả, quá hạn, phạt tạm tính/đã chốt, mã giao dịch.
- **Lỗi:** trạng thái rỗng (StateView). Không có xử lý lỗi mạng thật.
- **Mức triển khai:** UI 100%, **MOCK**.

### Flow 3 — Admin → Issue Card
- **Bắt đầu:** Dashboard (thao tác nhanh) / Thêm / Đầu đọc (thẻ trắng) / Chi tiết thẻ.
- **Bước (`IssueCardFragment.STEPS`):** 1 Chọn sinh viên (chưa có thẻ) → 2 Đầu đọc, thẻ trắng & thời hạn (1–4 năm) → 3 Thiết lập PIN (nhập 2 lần) + PUK 8 số tự sinh (ẩn/hiện) → 4 Ảnh thẻ (PickVisualMedia) → 5 Xem lại + xác nhận → 6 Hoàn tất (biên lai).
- **Điều kiện:** Admin; thẻ `UNISSUED`; sinh viên chưa có thẻ; PIN 4–6 số; PUK 8 số.
- **API cần:** `GET /api/readers?hasCard=false`, `GET /api/cards?status=UNISSUED`, `POST /api/cards/{id}/issue`.
- **Lỗi:** thẻ đã phát hành, SV đã có thẻ, PIN không khớp, kết quả chưa xác định (UNKNOWN_RESULT → biên lai "chờ đối soát").
- **Mức triển khai:** UI 100%, **MOCK**. Ảnh ở bước này **chưa** qua bộ nén ≤ 3.072 B.

### Flow 4 — Admin → Borrow Book
- **Bước (`BorrowFragment.STEPS`):** 1 Chọn thẻ (ưu tiên thẻ đang cắm) → 2 Chọn bản sao sẵn sàng → 3 Kiểm tra điều kiện (6 tiêu chí) → 4 Nhập PIN → 5 Xác nhận → 6 Biên lai.
- **Nhập:** thẻ, mã bản sao/tìm sách, PIN của chủ thẻ.
- **Điều kiện:** thẻ ACTIVE, chưa hết hạn, PIN chưa khóa, < 5 sách, không sách quá hạn, nợ ≤ 50.000đ; bản sao AVAILABLE; token PIN hợp lệ.
- **API cần:** `GET /api/cards/{id}/eligibility`, `GET /api/copies/borrowable`, `POST /api/cards/{id}/verify-pin`, `POST /api/circulation/borrow`.
- **Thành công:** biên lai hạn trả +14 ngày, counter +1.
- **Lỗi:** không đủ điều kiện (bước 3 chặn), sai PIN / khóa PIN (PinPad + màn "blocked" có lối sang PUK), AUTH_REQUIRED (token hết hạn → quay lại bước PIN), CARD_STATE, UNKNOWN_RESULT (biên lai chờ đối soát).
- **Mức triển khai:** UI 100%, **MOCK**.

### Flow 5 — Admin → Return Book
- **Bước (`ReturnFragment.STEPS`):** 1 Chọn thẻ → 2 Chọn sách đang mượn → 3 Thông tin quá hạn → 4 Chi tiết phí phạt (trừ số dư / ghi nợ) → 5 Nhập PIN → 6 Xác nhận → 7 Biên lai.
- **API cần:** `GET /api/cards/{id}/loans`, `GET /api/loans/{id}/return-quote`, `POST /api/cards/{id}/verify-pin`, `POST /api/circulation/return`.
- **Lỗi:** sai/khóa PIN, AUTH_REQUIRED, lượt mượn không thuộc thẻ, UNKNOWN_RESULT.
- **Ghi chú:** trả sách cho phép cả khi thẻ hết hạn (chỉ chặn PIN_BLOCKED/REVOKED/CANCELLED/UNISSUED qua `cardUsable()`).
- **Mức triển khai:** UI 100%, **MOCK**.

### Flow 6 — Admin → Top Up
- **Bước (`FinanceFragment`):** 1 Nhập số tiền (chế độ Nạp tiền) → 2 Nhập PIN → 3 Biên lai.
- **Điều kiện:** ≥ 10.000đ, bội số 1.000đ, số dư sau ≤ 5.000.000đ, PIN đúng.
- **API cần:** `POST /api/cards/{id}/verify-pin`, `POST /api/wallet/top-up` (đã khai báo).
- **Mức triển khai:** UI 100%, **MOCK**.

### Flow 7 — Admin → Pay Fine
- **Bước:** như Flow 6 ở chế độ Thanh toán phạt.
- **Điều kiện:** có nợ; số tiền ≤ nợ và ≤ số dư (thiếu → yêu cầu nạp riêng trước).
- **API cần:** `POST /api/wallet/pay-fine` (đã khai báo).
- **Mức triển khai:** UI 100%, **MOCK**.

### Flow 8 — Admin → Unblock PIN bằng PUK
- **Bắt đầu:** Chi tiết thẻ / Đầu đọc (thẻ khóa PIN) / màn "blocked" trong các wizard / PinSheet ("Mở khóa").
- **Bước (`PukFragment`):** 1 Nhập PUK 8 số (`verifyPuk`) → 2 PIN mới → 3 Xác nhận PIN mới → hoàn tất.
- **Điều kiện:** thẻ `PIN_BLOCKED`; PUK đúng; sai 5 lần → thẻ `CANCELLED` vĩnh viễn.
- **API cần:** `POST /api/cards/{id}/puk/verify`, `POST /api/cards/{id}/unblock`.
- **Lỗi:** WRONG_PUK (còn x/5), CARD_CANCELLED (màn hủy thẻ), thẻ không ở trạng thái khóa.
- **Mức triển khai:** UI 100%, **MOCK**. Lưu ý: PUK bị gửi 2 lần (verify rồi unblock) — cần thống nhất với Applet (mục 12).

### Flow 9 — Admin → Renew Card bằng PUK
- **Bước (`RenewFragment.STEPS`):** 1 Chọn hạn mới (+1 năm / +2 năm / Đến hết khóa học 31/08) → 2 Nhập PUK 8 số → dialog xác nhận → 3 Hoàn tất.
- **Điều kiện:** thẻ ACTIVE hoặc EXPIRED; hạn mới > hạn hiện tại; PUK hợp lệ. **Không dùng PIN.**
- **API cần:** `POST /api/cards/{id}/renew` `{puk, newExpiry}`.
- **Thành công:** hạn mới, bộ đếm PUK về 5/5, EXPIRED → ACTIVE.
- **Lỗi:** hạn không hợp lệ (bước 1, chặn nút), WRONG_PUK, CARD_CANCELLED (màn "Không thể gia hạn · thẻ đã bị hủy"), CARD_STATE.
- **Mức triển khai:** UI 100%, **MOCK**. Mới cập nhật, **chưa chạy thử trên emulator**.

### Flow 10 — Admin → Reconciliation
- **Màn hình:** Dashboard/Thêm/Đầu đọc/TxDetail → `ReconListFragment` → `ReconDetailFragment` (timeline, so sánh thẻ vs nhật ký) → "Kiểm tra lại" / "Chuyển điều tra".
- **Nguồn sự cố:** giao dịch ghi không nhận phản hồi (UNKNOWN_RESULT → PENDING), lệch counter.
- **Quy tắc:** recheck đọc lịch sử trên thẻ: có bản ghi → SUCCESS, không có → FAILED; **không tự chỉnh counter/số dư**.
- **API cần:** `GET /api/reconciliation`, `GET /api/reconciliation/{id}`, `POST …/{id}/recheck`, `POST …/{id}/escalate`.
- **Mức triển khai:** UI 100%, **MOCK**.

### Flow 11 — Card Reader → Insert Virtual Card → Check Status → Verify PIN → Protected Operations
- **Màn hình:** `ReaderFragment` (tab "Đầu đọc").
- **Trạng thái (`ReaderDeviceViewModel.State`):** EMPTY → (chọn thẻ qua `CardPicker`) PLACING → INSERTING → CONNECTING ("Backend → CardGateway · SELECT AID, GET_STATUS") → **CONNECTED** hoặc **ERROR** (thẻ không phản hồi, có "Thử lại") → REMOVING → REMOVED.
- **CONNECTED, trước PIN:** khối "JAVA CARD · GET_STATUS" (CardID, vòng đời, PIN còn, PUK còn) + khối "BACKEND · MYSQL" (họ tên, MSSV). Khung khóa + nút "Xác thực PIN để xem dữ liệu trên thẻ". Thẻ trắng → nút Phát hành. PIN khóa → lối sang PUK.
- **Sau PIN:** `ReaderDeviceViewModel.readProtected(token)` → khối "TRÊN THẺ · ĐỌC SAU XÁC THỰC PIN": số dư, nợ, sách đang mượn (n/5), hồ sơ mã hóa, hạn, counter, lịch sử; cảnh báo lệch counter → đối soát.
- **Tác vụ:** nút tới Mượn / Trả / Nạp‑Phạt / Chi tiết thẻ / Mở khóa PUK / Đối soát (mỗi tác vụ ghi lại tự yêu cầu PIN riêng).
- **Khóa lại dữ liệu bảo vệ khi:** rút thẻ, đặt lại, hoặc counter thẻ thay đổi sau giao dịch (`ReaderDeviceViewModel.lock()`, `refresh()`).
- **API cần:** `POST /api/reader/session` (cắm thẻ / GET_STATUS), `POST /api/cards/{id}/verify-pin`, `POST /api/cards/{id}/protected-data`, `DELETE /api/reader/session`.
- **Mức triển khai:** UI 100%, **MOCK**. Phần gated‑PIN mới cập nhật, **chưa chạy thử trên emulator**.

### Flow 12 — Wrong PIN Attempts → PIN Blocked
- **Nơi xảy ra:** mọi PinPad/PinSheet (Mượn, Trả, Nạp/Phạt, Đổi PIN, Sửa hồ sơ/ảnh, Đọc dữ liệu bảo vệ).
- **Hành vi:** sai → "PIN không đúng. Còn n lần thử" (rung + chấm đỏ); lần thứ 3 → `PIN_BLOCKED`, PinSheet hiện nút "Mở khóa", wizard chuyển màn `blocked()` có lối sang `PukFragment`. Đúng PIN → reset về 3/3.
- **Bằng chứng:** `MockBackend.checkPin()`, `WizardFragment.blocked()`, `PinSheet`.
- **Mức triển khai:** UI 100%, **MOCK**.

---

## 6. Card Reader & PIN/PUK Compliance

| # | Quy tắc | Kết luận | Bằng chứng / Giải thích |
|---|---|---|---|
| R1 | Trước VERIFY_PIN chỉ **hiển thị** từ Applet: CardID, trạng thái, PIN còn, PUK còn | **PASS (UI)** | `ReaderFragment.status()` chỉ render 4 trường này trong khối "JAVA CARD · GET_STATUS" |
| R1b | Trước VERIFY_PIN chỉ **đọc/nhận** 4 trường đó | **FAIL (hợp đồng dữ liệu)** | `CardRepository.readInserted()` / `MockBackend.readInsertedCard()` trả về **toàn bộ** `SmartCard` (balance, debt, history, borrowedCopies…). UI chỉ ẩn đi. Khi làm API thật cần DTO `CardStatusResponse` riêng |
| R2 | Tên + MSSV lấy từ MySQL qua Backend theo CardID | **PASS (mô phỏng)** | Khối "BACKEND · MYSQL"; nhưng hiện cùng nằm trong một đối tượng `SmartCard` chứ không phải lời gọi riêng |
| R3 | Không hiển thị dữ liệu bảo vệ trước khi xác thực PIN (màn Đầu đọc) | **PASS** | `ReaderFragment.locked()` vs `secured()`; `secured` chỉ có giá trị sau `readProtected(token)` |
| R3b | Các màn admin khác hiển thị số dư/nợ trước PIN | **CẦN THỐNG NHẤT** | `WizardFragment.header()` / `cardList()` và `CardDetailFragment` hiển thị số dư/nợ **từ MySQL** trước PIN. Không vi phạm nếu chấp nhận "dữ liệu MySQL ≠ dữ liệu chip" |
| R4 | Sau VERIFY_PIN đọc hồ sơ, sách đang mượn, số dư/nợ | **PASS (MOCK)** | `MockBackend.readProtectedData()` cần token, tiêu thụ token |
| R5 | Màn Student không cần VERIFY_PIN | **PASS** | `MyCardFragment`, `WalletFragment`, `MyLoansFragment` không gọi PinSheet; caption "đồng bộ từ Backend/MySQL" |
| R6 | RENEW_CARD: Admin nhập PUK 8 số | **PASS (MOCK)** | `RenewFragment.puk()` + `LibraryRules.isValidPuk()`; Backend mock kiểm tra lại trong `checkPuk()` |
| R7 | RENEW_CARD: Admin chọn hạn mới | **PASS (MOCK)** | `RenewFragment.choose()`; Backend mock kiểm tra `newExpiry > expiresAt` |
| R8 | RENEW_CARD không dùng PIN | **PASS** | `CardRepository.renew(cardId, puk, newExpiry)` không có tham số PIN/token |
| R9 | BORROW, RETURN, TOPUP, PAY_FINE yêu cầu PIN | **PASS (MOCK)** | `MockBackend.borrow/returnBook/topUp/payFine` đều gọi `requireToken()`; UI có bước Nhập PIN |
| R10 | Sau giao dịch thành công, phiên xác thực Applet kết thúc | **PASS (mô phỏng) / NOT VERIFIABLE (Applet thật)** | Token xóa trong `consumeToken()` (dùng 1 lần, TTL 2 phút); màn Đầu đọc khóa lại khi counter đổi. Việc Applet reset trạng thái PIN‑validated phải do Backend/Applet đảm bảo — không kiểm chứng được từ Android |
| R11 | Android không gửi APDU, không NFC/WebSocket tới thẻ | **PASS** | Không có `IsoDep`, `NfcAdapter`, WebSocket, byte APDU; Manifest chỉ có quyền `INTERNET` |
| R12 | UI lỗi: PIN sai | **PASS** | `PinPadView.showError`, "Còn n lần thử" |
| R13 | UI lỗi: PIN bị khóa | **PASS** | `WizardFragment.blocked()`, PinSheet nút "Mở khóa", Reader lối sang PUK |
| R14 | UI lỗi: thẻ hết hạn | **PASS** | Eligibility "Hạn sử dụng thẻ · Đã hết hạn"; trạng thái EXPIRED trên Reader/Detail |
| R15 | UI lỗi: nợ vượt ngưỡng | **PASS** | Eligibility "Nợ phạt > 50.000đ" |
| R16 | UI lỗi: sách quá hạn | **PASS** | Eligibility "Sách quá hạn · n cuốn"; LoanDetail note đỏ |
| R17 | UI lỗi: mất kết nối | **PARTIAL** | Thẻ không phản hồi (`NO_RESPONSE`) → Reader ERROR + Thử lại. Lỗi mạng HTTP chỉ có trong `RemoteBookRepository.adapt()` ("Không kết nối được máy chủ"); các module khác chưa có vì chưa có Remote |
| R18 | UI lỗi: kết quả giao dịch chưa xác định | **PASS (MOCK)** | `UNKNOWN_RESULT` → biên lai PENDING + sự cố đối soát; bật bằng công tắc trong Settings |
| R19 | Không lưu/ghi log PIN/PUK | **PASS** | Không có `android.util.Log`/`println`; PIN/PUK chỉ trong bộ nhớ, hash SHA‑256 trong mock; IssueCard xóa field sau khi ghi; Renew `pad.clear()` |
| R20 | Thu hồi thẻ có cần xác thực? | **CẦN THỐNG NHẤT** | `revokeCard()` chỉ cần lý do + quyền Admin, không PIN/PUK |

---

## 7. REST API Inventory

### 7.1 API **thực sự khai báo** trong `network/ApiService.java`

> Đây chỉ là khai báo phía Android. **Không có bằng chứng Backend đã hiện thực các endpoint này.** Mọi response bọc trong `ApiEnvelope<T> {success, data, code, message}`.

| Module | Method | Endpoint | Chức năng | Request DTO | Response DTO | Màn hình | Trạng thái |
|---|---|---|---|---|---|---|---|
| Auth | POST | `api/auth/login` | Đăng nhập | `LoginRequest{loginId,password,role}` | `UserAccount` | Login | Khai báo, **không dùng** |
| Book | GET | `api/books?q=&category=` | Tìm sách | — | `List<Book>` | Explore, BookList | Dùng bởi `RemoteBookRepository` (khi USE_MOCK=false) |
| Book | GET | `api/books/{id}` | Chi tiết sách | — | `Book` | BookDetail, AdminBookDetail | Dùng bởi Remote |
| Book | POST | `api/books` | Thêm sách | `BookRequest{book,initialCopies}` | `Book` | BookForm | Dùng bởi Remote |
| Book | PUT | `api/books/{id}` | Sửa sách | `BookRequest` | `Book` | BookForm | Dùng bởi Remote |
| Copy | GET | `api/books/{id}/copies` | Bản sao của sách | — | `List<BookCopy>` | CopyList | Dùng bởi Remote |
| Copy | GET | `api/copies/borrowable?q=` | Bản sao có thể mượn | — | `List<BookCopy>` | Borrow bước 2 | Dùng bởi Remote |
| Copy | POST | `api/books/{id}/copies` | Lưu bản sao | `CopyRequest{copyId,shelf,status}` | `BookCopy` | CopyList | Dùng bởi Remote |
| Card | GET | `api/cards/{id}` | Chi tiết thẻ | — | `SmartCard` | CardDetail | Khai báo, **không dùng** |
| Card | POST | `api/cards/{id}/verify-pin` | Xác thực PIN → token | `PinRequest{pin}` | `String` (token) | PinSheet, wizard | Khai báo, **không dùng** |
| Circulation | POST | `api/circulation/borrow` | Mượn | `BorrowRequest{cardId,copyId,pinToken}` | `LibraryTransaction` | Borrow | Khai báo, **không dùng** |
| Wallet | POST | `api/wallet/top-up` | Nạp tiền | `MoneyRequest{cardId,amount,pinToken}` | `LibraryTransaction` | Finance | Khai báo, **không dùng** |
| Wallet | POST | `api/wallet/pay-fine` | Trả phạt | `MoneyRequest` | `LibraryTransaction` | Finance | Khai báo, **không dùng** |

### 7.2 API **cần thiết nhưng chưa có** (đề xuất từ các method repository hiện có — chưa có bằng chứng trong tài liệu dự án)

| Module | Method | Endpoint đề xuất | Chức năng | Request DTO (đề xuất) | Response DTO (đề xuất) | Màn hình | Nguồn (method repository) | Trạng thái |
|---|---|---|---|---|---|---|---|---|
| Auth | POST | `/api/auth/logout` | Hủy phiên | — | — | Profile/More | `AuthRepository.logout` | Đề xuất |
| Auth | GET | `/api/me` | Thông tin tài khoản hiện tại | — | `UserAccount` | Splash/Profile | — | Đề xuất |
| Reader(SV) | GET | `/api/readers?q=&filter=` | Danh sách độc giả | — | `List<Reader>` | PatronList, Issue b1 | `ReaderRepository.list` | Đề xuất |
| Reader | GET | `/api/readers/{id}` | Chi tiết | — | `Reader` | PatronDetail, Profile | `get` | Đề xuất |
| Reader | POST/PUT | `/api/readers[/{id}]` | Thêm/sửa | `ReaderRequest` | `Reader` | PatronForm | `save` | Đề xuất |
| Card | GET | `/api/cards?q=&status=` | Danh sách thẻ | — | `List<CardSummary>` | CardList, pickers | `CardRepository.list` | Đề xuất |
| Card | GET | `/api/readers/{id}/card` (hoặc `/api/me/card`) | Thẻ của SV | — | `CardSummary` | MyCard, Home | `ofReader` | Đề xuất |
| Reader device | POST | `/api/reader/session` `{cardId}` | Cắm thẻ: SELECT AID + GET_STATUS + tra MySQL | `InsertCardRequest` | `CardStatusResponse{cardId,lifecycle,pinTriesLeft,pukTriesLeft,holderName,studentCode}` | Reader | `readInserted` | Đề xuất |
| Reader device | DELETE | `/api/reader/session` | Rút thẻ / kết thúc phiên | — | — | Reader | (cục bộ `eject`) | Đề xuất |
| Card | POST | `/api/cards/{id}/protected-data` | Đọc dữ liệu bảo vệ sau PIN | `{pinToken}` | `CardProtectedData` | Reader, CardDetail | `readProtected` | Đề xuất |
| Card | POST | `/api/cards/{id}/issue` | Phát hành | `IssueCardRequest{readerId,pin,years,photo?}` | `LibraryTransaction`(+PUK phiếu?) | IssueCard | `issue` | Đề xuất |
| Card | POST | `/api/cards/{id}/change-pin` | Đổi PIN | `{oldPin,newPin}` | `LibraryTransaction` | ChangePin | `changePin` | Đề xuất |
| Card | POST | `/api/cards/{id}/puk/verify` | Kiểm tra PUK | `{puk}` | `Boolean` | Puk b1 | `verifyPuk` | Đề xuất |
| Card | POST | `/api/cards/{id}/unblock` | Mở khóa + PIN mới | `{puk,newPin}` | `LibraryTransaction` | Puk | `unblock` | Đề xuất |
| Card | POST | `/api/cards/{id}/renew` | Gia hạn bằng PUK | `{puk,newExpiry}` | `LibraryTransaction` | Renew | `renew` | Đề xuất |
| Card | POST | `/api/cards/{id}/revoke` | Thu hồi | `{reason}` | `LibraryTransaction` | CardDetail | `revoke` | Đề xuất |
| Card | PUT | `/api/cards/{id}/profile` | Ghi hồ sơ lên thẻ | `{pinToken,name,faculty,cohort}` | `LibraryTransaction` | CardEdit | `updateProfile` | Đề xuất |
| Card | PUT (multipart) | `/api/cards/{id}/photo` | Ghi ảnh ≤ 3.072 B | `{pinToken}` + JPEG bytes | `LibraryTransaction` | CardEdit (ảnh) | `updatePhoto` | Đề xuất (hiện chỉ gửi URI + size) |
| Loan | GET | `/api/loans?filter=` | Lượt mượn active | — | `List<Loan>` | ActiveLoans | `activeLoans` | Đề xuất |
| Loan | GET | `/api/readers/{id}/loans?active=` | Lượt mượn của SV | — | `List<Loan>` | MyLoans, History | `loansOfReader` | Đề xuất |
| Loan | GET | `/api/cards/{id}/loans` | Lượt mượn theo thẻ | — | `List<Loan>` | Return b2 | `loansOfCard` | Đề xuất |
| Loan | GET | `/api/loans/{id}` | Chi tiết lượt mượn | — | `Loan` | LoanDetail | `get` | Đề xuất |
| Loan | GET | `/api/cards/{id}/eligibility` | Kiểm tra điều kiện mượn | — | `Eligibility` | Borrow b3 | `eligibility` | Đề xuất |
| Loan | GET | `/api/loans/{id}/return-quote` | Tính phạt khi trả | — | `ReturnQuote` | Return b3–4 | `quoteReturn` | Đề xuất |
| Loan | POST | `/api/circulation/return` | Trả sách | `ReturnRequest{cardId,loanId,pinToken}` | `LibraryTransaction` | Return | `returnBook` | Đề xuất |
| Tx | GET | `/api/transactions?group=&readerId=` | Nhật ký | — | `List<LibraryTransaction>` | TxList, Wallet | `journal` | Đề xuất |
| Tx | GET | `/api/transactions/{id}` | Chi tiết giao dịch | — | `LibraryTransaction` | TxDetail | `get` | Đề xuất |
| Dashboard | GET | `/api/dashboard/stats` | KPI | — | `DashboardStats` | AdminHome, FinOverview | `stats` | Đề xuất |
| Notice | GET | `/api/notices` | Thông báo | — | `List<Notice>` | Notifications, AdminHome | `notices` | Đề xuất |
| Notice | POST | `/api/notices/read` | Đánh dấu đã đọc | — | `Boolean` | Notifications | `markNoticesRead` | Đề xuất |
| Recon | GET | `/api/reconciliation` | Danh sách sự cố | — | `List<ReconIssue>` | ReconList | `list` | Đề xuất |
| Recon | GET | `/api/reconciliation/{id}` | Chi tiết | — | `ReconIssue` | ReconDetail | `get` | Đề xuất |
| Recon | POST | `/api/reconciliation/{id}/recheck` | Đọc lại thẻ, so sánh | — | `ReconIssue` | ReconDetail | `recheck` | Đề xuất |
| Recon | POST | `/api/reconciliation/{id}/escalate` | Chuyển điều tra | — | `ReconIssue` | ReconDetail | `escalate` | Đề xuất |

Ghi chú hợp đồng:
- Chưa có header `Authorization`/interceptor JWT, chưa có OkHttp timeout/logging, chưa có xử lý 401/403.
- `BASE_URL = http://10.0.2.2:8080/` (HTTP thuần, chỉ emulator) — cần HTTPS + network security config khi triển khai.
- Mã lỗi nghiệp vụ Android đang dùng (`model/Result.java`): `WRONG_PIN, PIN_BLOCKED, WRONG_PUK, CARD_CANCELLED, CARD_STATE, INVALID, NOT_ELIGIBLE, AUTH_REQUIRED, NO_RESPONSE, UNKNOWN_RESULT, NOT_FOUND, LOGIN` + `triesLeft`. Backend cần trả đúng các `code` này trong `ApiEnvelope`.

---

## 8. UI Implementation Status

| Câu hỏi | Trả lời (dựa trên code) |
|---|---|
| Java/XML hay Kotlin/Compose? | **Java + XML**, ViewBinding. Không có file `.kt`, không Compose. Nhiều phần UI dựng bằng code Java (`Steps`, `Rows`, `Entity`) thay vì XML |
| Single hay Multiple Activity? | **Single Activity** (`MainActivity`) + 40 Fragment destination |
| Kiến trúc? | **MVVM**: Fragment → ViewModel (LiveData, `Event` cho one‑shot) → Repository interface → Mock/Remote |
| Navigation? | Navigation Component (`nav_graph.xml`), 2 BottomNav theo vai trò, `RoleGuard` theo đối số `access` |
| Auth & role‑based navigation hoạt động? | **Có, ở chế độ mock**: login chọn vai trò, RoleGuard chặn sai vai trò. Phiên chỉ trong RAM, không token |
| Repository & API layer? | Repository: **đủ 8 interface**. API layer: Retrofit đã cấu hình; chỉ Book có Remote |
| Mock service/data source? | `demo/MockBackend`, `DemoDataStore`, `DemoSeeder`, 8 `Mock*Repository`, `MockExecutor` (độ trễ giả, công tắc "mạng nhanh") |
| Loading/error/empty states? | **Có**: `StateView` (loading/empty/error), `ListScreen`, busy overlay trong wizard (`view_processing.xml`), PinPad error, shake/pop animation |
| Quản lý phiên Card Reader? | **Có (mô phỏng)**: `ReaderDeviceViewModel` phạm vi Activity, state machine 8 trạng thái, token PIN dùng 1 lần, tự khóa lại dữ liệu bảo vệ |
| Tách Android khỏi APDU? | **Có**: không có mã APDU/NFC; chữ "SELECT AID, GET_STATUS" chỉ là nhãn hiển thị |
| Kiểm thử | 1 file `LibraryRulesTest` (6 test). Không có test ViewModel/Repository/UI |
| Lưu trữ cục bộ | Không Room/SharedPreferences cho dữ liệu nghiệp vụ; chỉ ảnh thẻ đã nén ở `filesDir/card_photos/` |

---

## 9. Missing Features & Gaps

### 9.1 Đã hoàn thành (ở mức app + mock)
- [x] Toàn bộ khung UI 2 vai trò, 40 màn hình, điều hướng, phân quyền theo vai trò.
- [x] 7 wizard nghiệp vụ thủ thư (Phát hành, Mượn, Trả, Nạp/Phạt, Đổi PIN, Mở khóa PUK, Gia hạn PUK) + màn Sửa hồ sơ/ảnh thẻ.
- [x] Đầu đọc thẻ ảo, GET_STATUS, gated‑PIN cho dữ liệu bảo vệ.
- [x] Luật nghiệp vụ đầy đủ trong `LibraryRules` + `MockBackend` (có thể dùng làm đặc tả cho Backend).
- [x] Nén ảnh thẻ ≤ 3.072 B đo byte thật (`PhotoCompressor`) — đây là code thực, không mock.
- [x] Mô phỏng sự cố + đối soát.

### 9.2 UI đã có nhưng chưa hoạt động thật
- [ ] Mọi chức năng gắn nhãn MOCK ở mục 3–4 (chưa có Backend).
- [ ] Công tắc cài đặt Student/Admin (`ProfileFragment.PREFS`) — không lưu, không tác dụng.
- [ ] Danh sách muốn đọc (`BookDetailFragment.WISH`) — RAM.
- [ ] Nhắc trả (toast mô phỏng).
- [ ] Ảnh thẻ: chỉ gửi URI cục bộ + số byte, không upload byte ảnh.

### 9.3 Chức năng còn thiếu
- [ ] Remote\*Repository cho 7/8 module.
- [ ] JWT/token phiên đăng nhập, interceptor, refresh, xử lý 401/403, lưu an toàn.
- [ ] Sinh viên tự đổi PIN (nếu đồ án yêu cầu).
- [ ] Màn Thông báo cho sinh viên / push.
- [ ] Xóa/ngừng độc giả, xóa sách, thanh lý bản sao.
- [ ] Phát hành thẻ dùng bộ nén ảnh ≤ 3.072 B.
- [ ] Xử lý xoay ảnh theo EXIF.
- [ ] Lỗi mạng/timeout thống nhất cho mọi module; retry/idempotency key cho giao dịch ghi.
- [ ] Test ViewModel/Repository/instrumented.

### 9.4 Flow chưa hoàn thiện
- Tất cả 12 flow: UI hoàn chỉnh, **dừng ở MockBackend**; chưa có bước nào chạm Backend thật.
- Flow 3 (Phát hành): ảnh chưa qua nén; PUK do Android sinh.
- Flow 8 (PUK): PUK gửi 2 lần (verify + unblock).
- Flow 11 (Reader): phiên đầu đọc chỉ ở phía app; chưa có khái niệm session phía Backend/CardGateway.

### 9.5 REST API cần nhưng chưa định nghĩa
- ~33 endpoint ở bảng 7.2. Các endpoint đã khai báo cần bổ sung: `ReturnRequest`, `CardStatusResponse`, `IssueCardRequest`, `RenewRequest`, `UnblockRequest`, `ChangePinRequest`, `ProfileRequest`, photo multipart.

### 9.6 Ưu tiên

| Ưu tiên | Hạng mục |
|---|---|
| **P0** (demo luồng chính) | Chốt hợp đồng API cho: login, reader session/GET_STATUS, verify‑pin, protected‑data, borrow, return, top‑up, pay‑fine, renew, unblock · Viết `RemoteAuth/Card/Loan/WalletRepository` · Interceptor JWT + xử lý lỗi mạng/UNKNOWN_RESULT · DTO `CardStatusResponse` chỉ chứa 4 trường + tên/MSSV · Chạy thử toàn bộ flow trên emulator |
| **P1** (hoàn chỉnh đồ án) | Remote cho Reader/Transaction/Recon/Dashboard/Notice · Issue card + ảnh nén + upload byte · Quyết định nơi sinh PUK · Thu hồi có xác thực · Lưu phiên an toàn · Test ViewModel/Repository · HTTPS |
| **P2** (nâng cao) | Thông báo/push cho SV, đổi PIN phía SV, muốn đọc đồng bộ, xóa/thanh lý dữ liệu, EXIF, báo cáo/xuất file, khóa phiên khi idle, in biên lai |

---

## 10. Risks & Architecture Conflicts

| # | Vấn đề | Mức độ | Chi tiết / Bằng chứng |
|---|---|---|---|
| K1 | Luật nghiệp vụ đang nằm trên Android | Cao (khi chuyển sang thật) | `MockBackend` + `LibraryRules` chạy trong app. Khi có Backend, **Backend phải là nguồn sự thật**; Android chỉ giữ validate hình thức (độ dài PIN/PUK, định dạng tiền). Nguy cơ hai nơi lệch luật |
| K2 | GET_STATUS trả về dữ liệu thừa | Trung bình | `readInserted()` trả `SmartCard` đầy đủ; UI ẩn nhưng dữ liệu đã nằm trên thiết bị. Vi phạm tinh thần "chỉ 4 trường trước PIN" ở tầng hợp đồng (R1b) |
| K3 | PUK sinh trên Android | Trung bình | `IssueCardFragment.genPuk()` dùng `SecureRandom` rồi gửi lên. Thường PUK nên do Backend/Applet sinh và trả về một lần để in phiếu |
| K4 | PIN của sinh viên nhập trên thiết bị của thủ thư và đi qua REST | Trung bình | `PinRequest{pin}` gửi plaintext trong body (cần HTTPS). Đây là hệ quả của kiến trúc đã chọn — cần chấp nhận rõ ràng |
| K5 | Model domain dùng luôn làm JSON response | Thấp–TB | `ApiService` trả `SmartCard`, `UserAccount`… trực tiếp; `SmartCard` chứa `pinHash`, `pukHash` (chỉ dùng trong mock). Cần DTO response riêng, không bao giờ nhận hash từ server |
| K6 | Không có xác thực phiên app | Cao (khi thật) | Không token, không interceptor; mọi endpoint hiện "mở" theo khai báo |
| K7 | HTTP thuần, BASE_URL cứng | Trung bình | `ApiConfig.BASE_URL = "http://10.0.2.2:8080/"` |
| K8 | Thu hồi thẻ không xác thực | Thấp–TB | Chỉ dựa quyền Admin |
| K9 | Phiên đầu đọc chỉ ở phía client | Trung bình | `ReaderDeviceViewModel` giữ `cardId`; Backend chưa có khái niệm phiên đầu đọc → nhiều thiết bị/nhiều quầy có thể xung đột |
| K10 | Chưa kiểm chứng trên thiết bị | Trung bình | Các màn mới (Reader gated‑PIN, Renew PUK, nén ảnh) đã build nhưng chưa chạy emulator |
| K11 | Thay đổi chưa commit | Thấp | 17 file sửa + 7 file mới của đợt đồng bộ design chưa commit/push lên `powdervi/SmartLibrary` |

**Không phát hiện** vi phạm các ràng buộc cứng: không APDU, không NFC, không WebSocket CardChannel, không chữ ký RSA/ECC, không signed permit, không log PIN/PUK.

---

## 11. Proposed Android Development Roadmap

| Giai đoạn | Nội dung | Ưu tiên |
|---|---|---|
| 0. Chốt hợp đồng | Thống nhất với System Architect: danh sách endpoint (bảng 7.2), DTO, mã lỗi `Result.*`, ngữ nghĩa token PIN, phiên đầu đọc | P0 |
| 1. Hạ tầng mạng | OkHttp (timeout, logging chỉ ở debug, **không log body chứa PIN/PUK**), AuthInterceptor JWT, xử lý 401 → về Login, HTTPS + `network_security_config` cho môi trường dev | P0 |
| 2. Remote repositories P0 | `RemoteAuthRepository`, `RemoteCardRepository` (readInserted/verifyPin/readProtected/renew/unblock), `RemoteLoanRepository` (eligibility/borrow/quoteReturn/return), `RemoteWalletRepository`; chuyển `RepositoryProvider` sang chọn theo `USE_MOCK` cho mọi module | P0 |
| 3. DTO response | `CardStatusResponse`, `CardSummary`, `CardProtectedDataResponse`…; mapper sang model UI; bỏ `pinHash/pukHash` khỏi luồng remote | P0 |
| 4. Kiểm thử end‑to‑end | Chạy 12 flow trên emulator với Backend thật + Simulator; kịch bản sai PIN/PUK, mất phản hồi | P0 |
| 5. Remote còn lại | Reader(SV), Transaction, Dashboard, Notice, Reconciliation | P1 |
| 6. Phát hành thẻ hoàn chỉnh | Ảnh qua `PhotoCompressor`, upload byte; PUK do Backend sinh | P1 |
| 7. Chất lượng | Unit test ViewModel/Repository (mock Retrofit), test UI cơ bản | P1 |
| 8. Nâng cao | Thông báo SV, đổi PIN SV, EXIF, idle lock, báo cáo | P2 |

Giữ nguyên Mock layer làm "Chế độ Demo" để trình bày khi Backend không sẵn sàng.

---

## 12. Questions Requiring System Architect Approval

1. **GET_STATUS DTO:** Backend có cam kết trả *chỉ* `cardId, lifecycle, pinTriesLeft, pukTriesLeft` + `holderName, studentCode` (MySQL) khi cắm thẻ không? Android sẽ bỏ việc nhận `SmartCard` đầy đủ.
2. **Số dư/nợ từ MySQL trước PIN:** Các wizard admin (Mượn/Trả/Nạp) và Chi tiết thẻ đang hiển thị số dư/nợ từ MySQL trước khi nhập PIN. Có chấp nhận không, hay phải ẩn cho tới khi xác thực?
3. **Token PIN:** Mô hình "verify‑pin trả token dùng 1 lần, TTL 2 phút, gắn với cardId" có khớp với Backend/Applet không? Applet có tự reset trạng thái PIN‑validated sau mỗi giao dịch ghi không?
4. **Đọc dữ liệu bảo vệ có tiêu thụ token không?** Hiện đọc xong thì token mất → giao dịch ghi kế tiếp phải nhập PIN lại. Đồng ý hay cho phép một phiên PIN dùng cho "đọc + 1 giao dịch"?
5. **Ai sinh PUK khi phát hành:** Android (hiện tại), Backend hay Applet?
6. **Mở khóa PUK:** giữ 2 lời gọi (verify PUK rồi unblock với PIN mới) hay gộp 1 lệnh APDU `UNBLOCK(puk,newPin)`? Số lần sai PUK đếm ở đâu?
7. **Gia hạn:** Applet có lưu hạn sử dụng không, hay chỉ MySQL? Gia hạn thành công có reset PUK về 5/5 (hiện mock làm vậy)? Các lựa chọn hạn (+1/+2 năm/đến hết khóa) do Android tính hay Backend trả về?
8. **Thu hồi thẻ:** có cần PUK/xác nhận cấp quản lý không? Có ghi gì xuống thẻ không?
9. **Ảnh thẻ:** Backend nhận byte JPEG (multipart/base64) ≤ 3.072 B và tự ghi lên thẻ? Backend có kiểm lại giới hạn byte không?
10. **Phiên đầu đọc:** Backend có quản lý session đầu đọc (theo quầy/thiết bị) không? Cần endpoint cắm/rút thẻ hay chỉ truyền `cardId` trong mỗi lệnh?
11. **UNKNOWN_RESULT:** Backend trả mã/HTTP nào khi CardGateway timeout? Android có cần `idempotencyKey` cho giao dịch ghi để retry an toàn?
12. **Đổi PIN:** chỉ tại quầy (hiện tại) hay sinh viên cũng được đổi trên app (cần thẻ ở đầu đọc → không khả thi nếu SV không có đầu đọc)?
13. **Xác thực app:** JWT (access/refresh)? Thời hạn? Sinh viên đăng nhập bằng MSSV + mật khẩu do ai cấp?
14. **Nguồn sự thật cho luật nghiệp vụ** (hạn mức 5 sách, 14 ngày, 2.000đ/ngày, nợ 50.000đ, nạp 10.000–5.000.000đ): xác nhận các giá trị và rằng Backend là nơi kiểm tra cuối cùng.
15. **Thông báo cho sinh viên:** có nằm trong phạm vi đồ án không (push/FCM hay chỉ trong app)?
