# ANDROID INITIAL AUDIT — SMART LIBRARY

> **Ngày audit:** 02/12/2026 · **Phạm vi:** toàn bộ repo Android `BookLibarary2` (module `app`).
> **Trạng thái mã nguồn:** commit `b102336` (main) **+ 17 file sửa và 7 file mới chưa commit** từ đợt đồng bộ Claude Design trước đó (không do lượt audit này tạo ra).
> **Phương pháp:** đọc source Java/XML, Gradle, Manifest, nav graph; đối chiếu Master Spec, APDU Contract, `thiet-ke-he-thong.pdf`; chạy Gradle build/test/lint. **Không sửa source code.**
> Bản audit trước (`../ANDROID_FUNCTIONAL_AUDIT.md`) vẫn giữ để tham khảo; tài liệu này **thay thế** nó vì đã đối chiếu thêm Master Spec + APDU Contract.

## Tài liệu nguồn đã đọc

| Tài liệu | Vị trí | Kết quả |
|---|---|---|
| Master Spec `SMART_LIBRARY_MASTER_SPEC_v1_0.md` | Root repo (đã `git add`, chưa commit) | Đã đọc §0–15; Phụ lục A (trùng APDU Contract), Phụ lục B (DDL) chỉ đọc lướt qua mục 7 |
| APDU Contract v1.0 | `C:\Users\Acer\Downloads\APDU_CONTRACT_SmartLibrary_v1.0.md` (**chưa có trong repo**) | Đã đọc toàn bộ |
| `thiet-ke-he-thong.pdf` (11 trang) | `C:\Users\Acer\Downloads\thiet-ke-he-thong.pdf` | Đã đọc toàn bộ |
| `smart_library_full.sql` | `C:\Users\Acer\Downloads\` | Không đọc riêng; dùng mô tả trong Master Spec §7 |
| `Đặc tả phân tích chi tiết_Thẻ thư viện thông minh.docx` | Không tìm thấy trong workspace | **MISSING SOURCE** (Master Spec coi là tài liệu cũ) |
| Source Backend Spring Boot, Applet ZIP | Không có trong workspace | **MISSING SOURCE** — không kiểm chứng được trạng thái Backend/Applet |

---

## 1. Executive Summary

- **Công nghệ đúng định hướng [CHỐT]:** Java 11 + XML Views + ViewBinding, Single Activity, Navigation Component, MVVM. Không Kotlin/Compose. (PDF thiết kế vẽ Kotlin/Compose, nhưng Master Spec đã chốt Java/XML.)
- **Phạm vi UI rộng:** 40 destination / 39 lớp Fragment phủ gần như toàn bộ use case Admin (A–G) và Student (U01–U09), gồm 7 wizard nghiệp vụ và màn Đầu đọc thẻ ảo.
- **Nghiệp vụ = MOCK:** mọi luồng chạy trên `demo/MockBackend` (RAM). `ApiConfig.USE_MOCK = true`; 7/8 repository không có bản Remote. **Không có chức năng nào đã tích hợp Backend hay Applet.**
- **Lệch hợp đồng:** Android đang theo hợp đồng tự đề xuất trước đây (`api/auth/login`, `api/cards/{id}/verify-pin` trả pinToken, envelope `{success,data,code,message}`), **không khớp** Master Spec (`/api/v1`, HTTP Basic + `/auth/me`, `card-sessions`, idempotencyKey). 20 xung đột được liệt kê ở `ANDROID_API_INVENTORY.md` §5.
- **Tuân thủ ràng buộc cứng:** không APDU, không NFC, không WebSocket tới thẻ, không JWT, không log PIN/PUK.
- **Thiếu:** U10 Đổi PIN của SV, A04 quản lý trạng thái tài khoản, C05 đọc ảnh từ thẻ, HTTP Basic client, card-session, xử lý 401/403.
- **Build/test thực tế (02/12/2026):** lệnh `./gradlew assembleDebug testDebugUnitTest lintDebug` (JBR Android Studio). `assembleDebug` và `testDebugUnitTest` báo **UP-TO-DATE** (đầu vào không đổi kể từ lần build thành công trước; APK `app/build/outputs/apk/debug/app-debug.apk` có sẵn; kết quả test: `LibraryRulesTest` 6 test, 0 failure, 0 error). `lintDebug` **không hoàn thành**: treo ở `lintAnalyzeDebug*` hơn 30 phút do máy chỉ còn ~0,5 GB RAM trống, đã dừng bằng `./gradlew --stop` → **chưa có kết quả lint**. Không chạy emulator/instrumented test (thiếu RAM, chưa có Backend/Simulator).

## 2. Source Structure

```
BookLibarary2/
├── AGENTS.md                       (tạo trong lượt này)
├── SMART_LIBRARY_MASTER_SPEC_v1_0.md
├── ANDROID_FUNCTIONAL_AUDIT.md     (audit trước, chưa commit)
├── README.md                       (đã sửa, chưa commit)
├── docs/                           (tạo trong lượt này)
├── design/prototype.dc.html        (design Claude Design — bản cũ)
├── build.gradle.kts · settings.gradle.kts · gradle/libs.versions.toml
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/AndroidManifest.xml
        ├── main/java/com/smartlibrary/app/   (137 file Java)
        ├── main/res/  (layout 37, navigation 1, menu 2, anim 8, xml 3, drawable…)
        └── test/java/com/smartlibrary/app/LibraryRulesTest.java
```

| Package | Số lớp (xấp xỉ) | Nội dung |
|---|---|---|
| `ui/` | 61 | 39 Fragment + `BaseFragment`, `WizardFragment` + 20 component |
| `viewmodel/` | 13 | Base + 12 ViewModel |
| `repository/` | 20 | 8 interface, `RepoCallback`, `RepositoryProvider`, 8 mock + `MockExecutor`, 1 remote |
| `network/` | 10 | `ApiClient`, `ApiConfig`, `ApiEnvelope`, `ApiService`, 6 DTO |
| `demo/` | 6 | `MockBackend`, `DemoDataStore`, `DemoSeeder`, `DemoCredentials`, `Hashing`, `LibraryRules` |
| `model/` | 20 | Domain model/enum |
| `utils/`, `navigation/` | 6 | `SessionManager`, `Fmt`, `Ui`, `Event`, `PhotoCompressor`, `RoleGuard` |

**Manifest:** 1 Activity (`MainActivity`, portrait, `adjustResize`); quyền duy nhất `INTERNET`; `allowBackup=false`; không có `networkSecurityConfig` (cleartext tới `10.0.2.2` dựa vào mặc định — với targetSdk 36 cleartext bị chặn mặc định ⇒ **RemoteBookRepository sẽ lỗi HTTP nếu bật** — cần kiểm chứng khi tích hợp).

**TODO/FIXME:** không có TODO trong Java; chỉ TODO mặc định của template trong `res/xml/data_extraction_rules.xml`.

## 3. Architecture Review

| Câu hỏi | Kết luận | Bằng chứng |
|---|---|---|
| Java/XML hay Kotlin/Compose? | Java + XML | Không có `.kt`; `buildFeatures.viewBinding = true` |
| Kiến trúc | MVVM + Repository + service locator | `viewmodel/*`, `repository/RepositoryProvider` |
| Navigation | Single Activity + `nav_graph.xml`, `BaseFragment.go()` | `MainActivity`, `ui/BaseFragment` |
| Phân quyền | Hoạt động ở client (role chọn tại Login) | `navigation/RoleGuard`, arg `access` |
| API layer | Có khung Retrofit, chỉ Book được nối | `network/*`, `repository/remote/RemoteBookRepository` |
| Mock ở đâu | `demo/*`, `repository/mock/*` | `ApiConfig.USE_MOCK=true` |
| Async | `MockExecutor` (Handler main thread + độ trễ), Retrofit `enqueue`, `PhotoViewModel` executor nền | `repository/mock/MockExecutor`, `viewmodel/PhotoViewModel` |
| Lifecycle/rotation | ViewModel giữ state; app khóa portrait; `ReaderDeviceViewModel` phạm vi Activity | Manifest `screenOrientation="portrait"` |

**Điểm tốt:** interface repository tách rõ, dễ thêm Remote; `Result<T>` thống nhất mã lỗi; UI có loading/empty/error; mock mô phỏng đúng nhiều quy tắc spec (3 lần PIN, 5 lần PUK, 5 sách, 14 ngày, 2.000đ/ngày, nợ 50.000đ, nạp ≤ 5 triệu không tự trừ nợ, UNKNOWN → đối soát không tự sửa).

**Điểm lệch kiến trúc mục tiêu:**
1. Luật nghiệp vụ nằm trong `demo/MockBackend` + `demo/LibraryRules` trên thiết bị (chấp nhận được cho Chế độ Demo, **không** được dùng khi tích hợp — Backend/Applet là nguồn sự thật).
2. Model domain dùng làm JSON response (`SmartCard` có `pinHash`, `pukHash`).
3. `CardStatus` gộp trạng thái Applet + quản lý + hết hạn (spec yêu cầu tách).
4. `TxType`/counter: mock tăng counter cho CHANGE_PIN/UNBLOCK/PROFILE/PHOTO — Applet contract chỉ tạo receipt/counter cho BORROW/RETURN/TOPUP/PAY_FINE/RENEW_CARD.
5. Không có card-session; phiên PIN mô phỏng bằng token.

## 4. Screen Inventory

40 destination (chi tiết, layout, args, điều hướng: `ANDROID_SCREEN_FLOW_MAP.md` §1).

| Nhóm | Màn hình |
|---|---|
| Public (2) | splash, login |
| Student (7) | studentHome, explore, myLoans, loanHistory, myCard, wallet, studentProfile |
| Dùng chung `ANY` (4) | bookDetail, loanDetail, txDetail, settings |
| Admin (27) | adminHome, reader, borrow, adminMore, returnBook, activeLoans, finance, finOverview, cards, cardDetail, cardEdit, issueCard, changePin, puk, renew, patrons, patronDetail, patronForm, books, adminBookDetail, bookForm, copies, txList, recon, reconDetail, notifications, adminProfile |

**Trùng lặp:** `ProfileFragment` (2 destination); `BookDetailFragment` vs `AdminBookDetailFragment`; `FinanceFragment` gộp Nạp/Phạt; `CardEditFragment` gộp Hồ sơ/Ảnh. Không phát hiện màn hình chết (mọi destination đều có đường vào).

**Nút/hành động chưa có chức năng thật (UI ONLY):** "Nhắc trả" (`LoanDetailFragment`, toast mô phỏng); công tắc cài đặt trong `ProfileFragment` (âm báo, tự ngắt, in biên lai, khóa phiên 5 phút, nhắc hạn, sách mới, vân tay) — lưu `static PREFS`, không tác dụng; "Muốn đọc" (`BookDetailFragment.WISH`).

## 5. Student Features Audit

| ID | Feature | Screen | ViewModel | Mock? | REST thật? | DTO | Thiếu ở bước | Phân quyền | Status |
|---|---|---|---|---|---|---|---|---|---|
| U01 | Login/Logout | LoginFragment, ProfileFragment | `AuthViewModel` | Có (`MockBackend.login`) | Không | `LoginRequest` (declared) | Basic `/auth/me`, lưu credential, role từ server | Role chọn ở client ❌ | MOCK |
| U02 | Home | StudentHomeFragment | `StudentViewModel` | Có | Không | — | `/students/me*` | USER ✓ | MOCK |
| U03 | Profile | ProfileFragment | `StudentViewModel`/`PatronViewModel` | Có | Không | — | `/students/me`; hiện tra theo `readerId` client giữ | USER ✓ (ownership dựa client ❌) | MOCK |
| U04 | Digital card | MyCardFragment | `StudentViewModel` | Có | Không | — | `lastSyncedAt`, endpoint thẻ của tôi | ✓, nhãn "Backend/MySQL" ✓ | MOCK |
| U05 | Book search | Explore, BookDetail | `BookViewModel` | Có (Remote sẵn) | Có khung | `ApiService.books/book` | Path `/api/v1`, Basic | ✓ | MOCK |
| U06 | Current loans | MyLoansFragment | `StudentViewModel`/`LoanViewModel` | Có | Không | — | `/students/me/loans` | ✓ | MOCK |
| U07 | Loan detail/history | LoanDetail, LoanHistory | `LoanViewModel` | Có | Không | — | như trên | ✓ | MOCK |
| U08 | Wallet & fines | WalletFragment | `StudentViewModel` | Có | Không | — | `/students/me/wallet` | ✓, không cần PIN ✓ | MOCK |
| U09 | Transactions | Wallet → TxDetail | `TransactionViewModel` | Có | Không | — | `/students/me/transactions` | ✓ | MOCK |
| U10 | Change card PIN | — | — | — | — | — | Toàn bộ | — | **NOT FOUND** |

Thêm: cảnh báo quá hạn (MOCK), empty states (`StateView`), thông báo/push (NOT FOUND), wishlist (UI ONLY).

## 6. Admin Features Audit

Bảng đầy đủ A01–G05 kèm UI/Logic/API/Tested/Priority: `ANDROID_IMPLEMENTATION_STATUS.md` §3. Tóm tắt bằng chứng:

| Nhóm | Kết luận | Bằng chứng chính |
|---|---|---|
| A01–A03 | MOCK | `LoginFragment`, `ui/admin/reader/*`, `MockBackend.listReaders/saveReader` |
| A04 | NOT FOUND | Không có màn/endpoint users |
| B01 Chọn thẻ ảo | MOCK | `ReaderDeviceViewModel.insert/connect`, `CardPicker.show` |
| B02 Phát hành | MOCK | `IssueCardFragment` (6 bước), `MockBackend.issueCard`; PUK sinh bằng `SecureRandom` (`genPuk`) |
| B03 GET_STATUS | PARTIAL | `ReaderFragment.status()` đúng UI; `MockBackend.readInsertedCard` trả cả `SmartCard` |
| B04 VERIFY_PIN | MOCK | `PinSheet`, `MockBackend.verifyPin/checkPin/consumeToken` |
| B05 Unblock | MOCK | `PukFragment`, `MockBackend.verifyPuk/unblockPin` |
| B06 Renew | MOCK | `RenewFragment`, `MockBackend.renewCard(cardId, puk, newExpiry)` |
| B07 Revoke | MOCK | `CardDetailFragment` dialog, `MockBackend.revokeCard` |
| B08 Lịch sử thẻ | MOCK | `SmartCard.history` hiển thị ở `CardDetailFragment`; Applet GET_HISTORY chưa có |
| C01–C03 | MOCK | `IssueCardFragment`, `MockBackend.readProtectedData`, `CardEditFragment` + `updateProfile` |
| C04 | PARTIAL | `utils/PhotoCompressor.compress` (nén thật, đo byte), `MockBackend.updatePhoto` (mock) |
| C05 | NOT FOUND | — |
| D01–D05 | MOCK (Remote sẵn) | `ui/admin/book/*`, `RemoteBookRepository` |
| E01–E02 | MOCK | `BorrowFragment`, `ReturnFragment`, `MockBackend.borrow/returnBook/quoteReturn`, `LibraryRules.checkBorrow` |
| F01–F05 | MOCK | `FinanceFragment`, `MockBackend.topUp/payFine`, `TxDetailFragment`, `WizardFragment.done` |
| G01–G05 | MOCK / G03 PARTIAL | `TxListFragment`, `ReconList/DetailFragment`, `MockBackend.recheck/escalate`, `CardListFragment` lọc REVOKED |

## 7. User Flow Audit

Bảng 21 flow (entry, màn hình, input, validation, API, loading/success/error, back, status, file): `ANDROID_SCREEN_FLOW_MAP.md` §7. Kết luận:

- **Có và chạy trên mock (19):** F01–F05, F07–F21.
- **NOT FOUND (1):** F06 Student → Change PIN.
- **PARTIAL đặc biệt:** F13 (ảnh: nén thật, ghi thẻ mock), F10/F12 (không có session Backend).
- **Không flow nào đạt end-to-end thật.**

## 8. Authentication & Role Review

| Hạng mục | Target | Current | Kết luận |
|---|---|---|---|
| Cơ chế | HTTP Basic, mọi request | Không header | ❌ NOT IMPLEMENTED |
| Endpoint login | `GET /api/v1/auth/me` | `POST api/auth/login` (declared, unused) + mock | ❌ CONFLICT |
| Nguồn role | Server | Người dùng chọn (`LoginFragment.pick`) | ❌ CONFLICT |
| Enum role | `ADMIN/STUDENT` | `ADMIN/USER` | ⚠️ cần mapper |
| Lưu secret | Keystore/Encrypted hoặc RAM | Không lưu credential, chỉ `UserAccount` RAM | ✓ an toàn, chưa đủ cho Basic |
| Logout | Xóa credential | `SessionManager.end()` + điều hướng login | ✓ |
| Guard màn hình | Theo role | `RoleGuard` + `access` | ✓ (client) |
| Ownership `/me` | Server quyết | Client truyền `readerId` | ❌ |
| Demo credential | Không hardcode | Login điền sẵn `DemoCredentials`; Puk/Renew hiện "PUK demo: 12345678" | ⚠️ chỉ chấp nhận ở Chế độ Demo |
| 401/403 | Về login / báo không đủ quyền | Không có | ❌ |

## 9. Card Reader Compliance

| # | Quy tắc (Master Spec §3.2, prompt §6) | Kết luận | Bằng chứng |
|---|---|---|---|
| R1 | Trước PIN chỉ **hiển thị** CardID/state/pinTries/pukTries từ chip | PASS (UI) | `ReaderFragment.status()` |
| R2 | Trước PIN chỉ **nhận** 4 trường đó | FAIL (data contract) | `CardRepository.readInserted` → `SmartCard` đầy đủ |
| R3 | Tên/MSSV từ MySQL, ghi rõ nguồn | PASS | Khối "BACKEND · MYSQL (tra theo CardID)" |
| R4 | Không hiển thị loans/balance như dữ liệu chip trước PIN (màn Reader) | PASS | `locked()` vs `secured()` |
| R4b | Màn admin khác hiển thị số dư/nợ MySQL trước PIN | NEEDS DECISION | `WizardFragment.header/cardList`, `CardDetailFragment` — spec cho phép nếu ghi rõ là MySQL; hiện chưa ghi nguồn ở header wizard |
| R5 | Sau PIN: profile/borrowed/history/balance | PASS (MOCK) | `MockBackend.readProtectedData` |
| R6 | Xử lý PIN sai / còn lượt / khóa | PASS (MOCK) | `PinPadView.showError`, `WizardFragment.blocked`, `PinSheet` |
| R7 | Thẻ bị hủy (DESTROYED) | PASS (MOCK) | `CARD_CANCELLED` → màn hủy thẻ (`PukFragment`, `RenewFragment.cancelled`) |
| R8 | Session không hợp lệ (6982) | PASS (MOCK) | `AUTH_REQUIRED` → quay lại bước PIN |
| R9 | Mất kết nối Simulator | PARTIAL | `NO_RESPONSE` ở Reader (ERROR + Thử lại); lỗi HTTP/timeout chưa có cho đa số module |
| R10 | RENEW dùng PUK 8 số + hạn mới, không PIN | PASS (MOCK) | `RenewFragment`, `CardRepository.renew(cardId, puk, newExpiry)` |
| R11 | BORROW/RETURN/TOPUP/PAY_FINE cần PIN | PASS (MOCK) | `MockBackend.requireToken` |
| R12 | Sau giao dịch ghi phải VERIFY lại | PASS (MOCK) / NOT VERIFIABLE (Applet) | token 1 lần; Reader khóa lại khi counter đổi |
| R13 | UNKNOWN không khẳng định kết quả, không retry | PASS (MOCK) | `WizardFragment.done` biên lai "chờ đối soát"; không có retry tự động |
| R14 | Thẻ hết hạn | PASS (MOCK) | Eligibility "Hạn sử dụng thẻ"; trạng thái EXPIRED (spec: SW 6901 — chưa có code riêng) |
| R15 | Student không cần PIN, phân biệt snapshot | PASS | `MyCardFragment` caption; chưa hiện `lastSyncedAt` |
| R16 | Không APDU/NFC/WebSocket | PASS | Không có `IsoDep/NfcAdapter/WebSocket`; chỉ quyền INTERNET |
| R17 | Không log/lưu PIN/PUK | PASS | Không có `android.util.Log`; `IssueCardFragment` xóa field sau ghi; `RenewFragment` `pad.clear()` |
| R18 | Không coi mock là tích hợp | PASS (tài liệu) | Nhãn "(mô phỏng)" ở một số toast; README ghi Chế độ Demo |

## 10. REST API Inventory

Chi tiết: `ANDROID_API_INVENTORY.md`. Tóm tắt:
- 13 endpoint khai báo trong `network/ApiService`; 7 được `RemoteBookRepository` dùng (khi `USE_MOCK=false`); 6 chỉ khai báo.
- ≈ 35 thao tác repository chỉ có mock; ánh xạ sang endpoint Master Spec hoặc đề xuất mới.
- 0 endpoint được Backend xác nhận. 20 Contract Conflicts (CC-01…CC-20).
- Chưa có: Basic interceptor, OkHttp timeout, parse error body, xử lý 401/403/409/422, idempotencyKey, `/api/v1`.

## 11. Bugs / Risks / Missing Features

### 11.1 Rủi ro & lỗi tiềm ẩn

| # | Mức | Mô tả | Vị trí |
|---|---|---|---|
| K1 | Cao | Hợp đồng API lệch Master Spec (auth, path, session, envelope) | `network/ApiService`, `network/dto/*` |
| K2 | Cao | Không có HTTP Basic, role tin client | `LoginFragment`, `SessionManager` |
| K3 | Cao | Luật nghiệp vụ trên client (mock) có nguy cơ bị giữ lại khi tích hợp | `demo/MockBackend`, `demo/LibraryRules` |
| K4 | TB | GET_STATUS nhận dư dữ liệu bảo vệ | `CardRepository.readInserted` |
| K5 | TB | `SmartCard` chứa `pinHash/pukHash` — không được nhận từ server | `model/SmartCard` |
| K6 | TB | `CardStatus` gộp 3 loại trạng thái | `model/CardStatus` |
| K7 | TB | Counter mock tăng cho lệnh không tạo receipt | `model/TxType.writesCard`, `MockBackend.commit` |
| K8 | TB | Cleartext HTTP + không `networkSecurityConfig` → Remote có thể bị chặn trên targetSdk 36 | `ApiConfig`, Manifest |
| K9 | TB | Demo credential hiển thị/điền sẵn trong UI | `LoginFragment:44`, `PukFragment:81`, `RenewFragment:168` |
| K10 | TB | Phiên đầu đọc chỉ ở client → xung đột đa thiết bị | `ReaderDeviceViewModel` |
| K11 | TB | Ảnh: chỉ gửi URI cục bộ; không xoay EXIF; Issue chưa nén | `CardEditFragment`, `IssueCardFragment` |
| K12 | TB | Các màn đợt đồng bộ design (Reader gated‑PIN, Renew, Photo) đã build nhưng **chưa chạy emulator** | — |
| K13 | Thấp | 24 file thay đổi chưa commit + Master Spec mới `git add` | git status |
| K14 | Thấp | APDU Contract chưa có trong repo (chỉ ở Downloads) — agent khác clone repo sẽ thiếu | — |

### 11.2 Thiếu chức năng

U10 Đổi PIN SV · A04 Quản lý trạng thái tài khoản · C05 Đọc ảnh từ thẻ · G03 Đối soát số dư/nợ · Card-session · Basic Auth client · Remote cho 7 module · Test ViewModel/Repository/UI.

### 11.3 Câu hỏi cần nhóm/Architect chốt (bổ sung cho Master Spec §14)

1. Endpoint gia hạn: `POST /card-sessions/{id}/renew` (spec §5.3) hay `POST /cards/{id}/renew` (prompt onboarding)?
2. U10: sinh viên đổi PIN qua card-session nào (tại quầy dưới quyền admin hay tự tạo session)?
3. Dữ liệu bảo vệ: Android gọi 4 endpoint (profile/borrowed/history/balance) hay Backend có endpoint gộp?
4. Envelope response chính thức (OD-04) và tên mã lỗi cho `63Cx` (PIN/PUK sai).
5. Nguồn sinh PUK/CardID khi phát hành (OD-07): Admin nhập, Backend sinh, hay Android sinh như hiện tại?
6. Upload ảnh: multipart hay base64? Backend có kiểm lại ≤ 3.072 B?
7. Header wizard admin hiển thị số dư/nợ MySQL trước PIN — chấp nhận (kèm nhãn nguồn) hay ẩn?
8. Chế độ Demo (mock) có được giữ trong bản nộp đồ án không, và gắn nhãn thế nào để không bị hiểu là tích hợp thật?

## 12. Recommended Roadmap

Theo thứ tự Master Spec §11 và prompt §17, sau khi đối chiếu những gì đã có (UI gần như đủ ⇒ trọng tâm là tích hợp):

| Phase | Việc Android | Phụ thuộc | Ưu tiên |
|---|---|---|---|
| 0 — Contract | Chốt CC-01…CC-20 với Backend; thống nhất envelope, mã lỗi, card-session | Backend Agent | P0 |
| 1 — Foundation | `AuthInterceptor` Basic, `RemoteAuthRepository` (`/auth/me`), lưu credential an toàn, role từ server, xử lý 401/403; `RemoteReaderRepository` (`/students`, `/students/me`); `networkSecurityConfig` cho dev; đổi path `/api/v1` | Backend `/auth/me`, students | P0 |
| 2 — Smart Card Core | `sessionId` trong `ReaderDeviceViewModel`; `CardStatusResponse`; verify-pin theo session; issue (DTO mới + idempotencyKey + ảnh nén); profile get/set; change-pin/unblock (1 bước); photo get/put | Backend card-sessions; Applet 9 handler + sửa C-02/C-03 | P0 |
| 3 — Library | Book/copy theo spec; loans list; borrow/return (precheck, idempotency, UNKNOWN) | Applet BORROW/RETURN | P1 |
| 4 — Wallet & Recon | topups/fine-payments, receipt DTO, balance/history, transactions, reconciliation, revoke; Renew khi INS 34 sẵn sàng | Applet TOPUP/PAY_FINE/GET_BALANCE/GET_HISTORY/RENEW | P1 |
| 5 — Integration & Testing | Test ViewModel/Repository (MockWebServer), UI test luồng chính, E2E với Simulator, multi-card | Toàn hệ thống | P1 |
| Bổ sung | U10, A04, C05, G03, thông báo SV, EXIF | Quyết định nhóm | P1/P2 |

**Không làm trong lượt audit này:** không sửa code, không đổi dependency, không đổi navigation.
