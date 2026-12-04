# ANDROID PROJECT CONTEXT — SMART LIBRARY

> **Mục đích:** giúp developer/AI Agent mới hiểu Android app của Smart Library mà không cần đọc lịch sử chat.
> **Cập nhật lần cuối:** 02/12/2026 · **Trạng thái mã nguồn tại thời điểm viết:** commit `b102336` + thay đổi chưa commit (đợt đồng bộ Claude Design).
> **Tài liệu liên quan:** [`ANDROID_IMPLEMENTATION_STATUS.md`](ANDROID_IMPLEMENTATION_STATUS.md) · [`ANDROID_INITIAL_AUDIT.md`](ANDROID_INITIAL_AUDIT.md) · [`ANDROID_SCREEN_FLOW_MAP.md`](ANDROID_SCREEN_FLOW_MAP.md) · [`ANDROID_API_INVENTORY.md`](ANDROID_API_INVENTORY.md) · [`../SMART_LIBRARY_MASTER_SPEC_v1_1.md`](../SMART_LIBRARY_MASTER_SPEC_v1_1.md) (v1.0 giữ làm lịch sử)

Quy ước: **CURRENT** = những gì source Android đang làm. **TARGET** = kiến trúc/hợp đồng mục tiêu theo Master Spec. Không nhầm hai thứ này.

---

## 1. Project Overview

Smart Library là hệ thống thẻ thư viện thông minh dùng **Java Card mô phỏng** (không có reader vật lý, không NFC). Đồ án gồm 3 phần do các thành viên khác nhau phụ trách:

| Phần | Repo/vị trí | Trạng thái (theo Master Spec, 02/12/2026) |
|---|---|---|
| Android App (repo này) | `powdervi/SmartLibrary` | UI đầy đủ, nghiệp vụ chạy trên **mock in-memory**, chưa tích hợp Backend |
| Spring Boot Backend | repo riêng (không có trong workspace) | Đang bắt đầu Basic Auth + Student + Card metadata — **chưa kiểm chứng** |
| Java Card Applet | `The_Thu_Vien.zip` (không có trong workspace) | 9/17 INS có handler, **chưa test tích hợp** |

Android là **một ứng dụng duy nhất** cho hai vai trò `ADMIN` (thủ thư) và `STUDENT` (sinh viên).

## 2. Overall Smart Library Architecture (TARGET — [CHỐT])

```text
 ADMIN / STUDENT
       │
 ANDROID APP (Java + XML)
       │  HTTPS · REST/JSON · HTTP Basic
 SPRING BOOT (Modular Monolith)
   ├── MySQL (10 bảng)
   └── CardGateway → VirtualCardManager → APDU transport → Java Card Simulator → LibraryApplet
```

- Android **chỉ** nói chuyện với Spring Boot qua REST.
- Backend chịu trách nhiệm encode/decode APDU, map Status Word, quản lý phiên thẻ ảo.
- Lưu ý: `thiet-ke-he-thong.pdf` (trang 2–3) vẽ Android là *Kotlin/Jetpack Compose*; Master Spec §2.1 đã **[CHỐT] Java + XML**. Áp dụng Master Spec (mới hơn).

## 3. Android Responsibilities

**Được làm:** hiển thị UI, navigation theo role, validate hình thức dữ liệu nhập (độ dài PIN/PUK, định dạng tiền), gọi REST, hiển thị loading/success/error/empty/UNKNOWN, quản lý credential Basic phía client, mô phỏng thao tác Card Reader (chọn thẻ ảo), hiển thị kết quả Backend trả về.

**Không được làm:** gửi/parse APDU; kết nối Simulator; NFC/WebSocket tới thẻ; tự quyết nghiệp vụ mượn/trả thay Backend; mã hóa DEK/KEK; truy cập MySQL; tự sinh kết quả nghiệp vụ rồi coi là thật.

## 4. Backend Responsibilities (TARGET)

Tài khoản & phân quyền (Spring Security HTTP Basic + BCrypt); sinh viên; sách/bản sao; phiếu mượn; giao dịch tài chính; metadata thẻ (`cards`); nhật ký `card_operations`; biên nhận `card_transactions`; thu hồi `card_revocations`; đối soát `reconciliation_issues`; CardGateway/VirtualCardManager; idempotency cho lệnh ghi; xử lý `UNKNOWN`.

## 5. Java Card Responsibilities (TARGET)

PIN (4–6 số, sai 3 lần khóa), PUK (8 số, sai 5 lần → DESTROYED), trạng thái thẻ (`BLANK/ACTIVE/PIN_BLOCKED/DESTROYED`), hồ sơ mã hóa 100B, ảnh JPEG ≤ 3.072B mã hóa (khối 240B), ≤ 5 sách đang mượn, số dư/nợ, lịch sử vòng 30 bản ghi, counter, biên nhận 37B.

## 6. Authentication — HTTP Basic ([CHỐT])

- Login: Android gọi `GET /api/v1/auth/me` với `Authorization: Basic base64(username:password)`; server trả `{id, username, role, status, studentId}`; Android điều hướng theo **role do server trả**.
- Mọi request bảo vệ tiếp tục gửi header Basic. **Không JWT, không access/refresh token, không `/auth/login`, không `/auth/logout` server.**
- Logout = xóa credential + trạng thái phiên phía client.
- Không log password; không lưu plaintext trong SharedPreferences thường (dùng Android Keystore/EncryptedSharedPreferences hoặc yêu cầu nhập lại). Bắt buộc HTTPS khi qua mạng.
- **Ba cơ chế độc lập:** Basic (đăng nhập app) ≠ PIN (thao tác chip) ≠ PUK (khôi phục/quản trị thẻ). Khóa tài khoản không khóa thẻ và ngược lại.

**CURRENT (Phase 1, 03/12/2026):** `RemoteAuthRepository` gọi `GET /api/v1/auth/me` với Basic; vai trò từ Backend (`Role.fromBackend`: `STUDENT`→`Role.USER`); credentials chỉ trong RAM (`network/CredentialStore`), gắn bởi `network/BasicAuthInterceptor` (chỉ tới origin Backend); logout xóa credentials + phiên; 401 giữa phiên → `SessionManager.expire()` → về Login. Chế độ Demo (`-Psmartlib.remoteAuth=false`) giữ `MockAuthRepository` và lựa chọn vai trò. Chưa chạy với Backend thật. Xem `ANDROID_API_INVENTORY.md` §4.

## 7. ADMIN / STUDENT Roles

| Role (spec) | Enum trong code | Điều hướng |
|---|---|---|
| `ADMIN` | `model.Role.ADMIN` | Bottom nav Admin: Tổng quan · Đầu đọc · Mượn sách · Thêm |
| `STUDENT` | `model.Role.USER` (**tên khác spec**) | Bottom nav Student: Trang chủ · Khám phá · Sách của tôi · Thẻ · Hồ sơ |

Phân quyền màn hình: đối số `access` (`PUBLIC|ANY|ADMIN|USER`) trên mỗi destination trong `res/navigation/nav_graph.xml`, kiểm tra bởi `navigation/RoleGuard.canAccess()` trong `MainActivity.onDestination()`.

## 8. Functional Requirements (mã theo `thiet-ke-he-thong.pdf` & Master Spec §1.2–1.3)

- **Student:** U01 Login/Logout · U02 Home · U03 Hồ sơ · U04 Thẻ điện tử · U05 Tìm sách · U06 Sách đang mượn · U07 Lịch sử mượn/trả · U08 Số dư/nợ · U09 Giao dịch/biên nhận · U10 Đổi PIN thẻ (qua Applet, đúng thẻ ảo của SV).
- **Admin:** A01–A04 tài khoản & độc giả · B01–B08 Smart Card · C01–C05 hồ sơ/ảnh trên thẻ · D01–D05 sách · E01–E02 mượn/trả · F01–F05 ví/phạt · G01–G05 nhật ký/đối soát/thu hồi.
- Trạng thái triển khai từng mục: [`ANDROID_IMPLEMENTATION_STATUS.md`](ANDROID_IMPLEMENTATION_STATUS.md).

## 9. Card Reader Rules (TARGET — Master Spec §3.2, §9.2)

1. **Insert:** Admin chọn thẻ ảo → Backend tạo session → SELECT AID → `GET_STATUS`.
2. **Trước VERIFY_PIN:** chỉ hiển thị từ chip `CardID, state, pinTriesLeft, pukTriesLeft`; tên/MSSV được phép nhưng phải ghi rõ là **dữ liệu MySQL**. Không hiển thị loans/balance/debt như dữ liệu chip.
3. **Sau VERIFY_PIN:** `GET_INFO`, `GET_PHOTO`, `GET_BORROWED`, `GET_HISTORY`, `GET_BALANCE` (4 lệnh sau chưa có handler Applet).
4. **PIN:** sai → còn x lượt (`63Cx`); 0 → PIN blocked (`6983`); DESTROYED khi PUK sai 5 lần; session không hợp lệ (`6982`); mất kết nối Simulator.
5. **RENEW_CARD:** PUK 8 số + hạn mới; **không dùng PIN**.
6. **BORROW/RETURN/TOPUP/PAY_FINE:** cần PIN; thành công → Applet xóa phiên PIN, giao dịch tiếp theo phải VERIFY lại.
7. **UNKNOWN:** mất phản hồi sau lệnh ghi → không khẳng định thành công/thất bại, không tự retry, chuyển đối soát.
8. **Student screens** hiển thị snapshot MySQL, không cần VERIFY_PIN; phải ghi rõ là dữ liệu server.

**CURRENT:** quy tắc 2, 3, 5, 6, 7, 8 được mô phỏng ở UI + `MockBackend`; xem đánh giá chi tiết `ANDROID_INITIAL_AUDIT.md` §9.

## 10. API Contract References

- Danh mục endpoint mục tiêu: Master Spec §5 (toàn bộ đánh dấu **[ĐỀ XUẤT]**, chưa được Backend xác nhận).
- Envelope lỗi đề xuất: `{ "error": {"code","message","requestId"} }` — **chưa chốt (OD-04)**.
- Inventory thực tế Android + xung đột: [`ANDROID_API_INVENTORY.md`](ANDROID_API_INVENTORY.md).

## 11. APDU Contract Context

- Nguồn: `C:\Users\Acer\Downloads\APDU_CONTRACT_SmartLibrary_v1.0.md` (chưa có bản trong repo) và Phụ lục A của Master Spec — **[BASELINE, chưa frozen]**.
- 17 INS: `01 ISSUE_CARD, 04 GET_STATUS, 20 VERIFY_PIN, 24 CHANGE_PIN, 2C UNBLOCK, 30 GET_INFO, 31 SET_INFO, 32 GET_PHOTO, 33 SET_PHOTO` (có handler) · `34 RENEW_CARD, 40 BORROW, 42 RETURN, 44 GET_BORROWED, 46 GET_HISTORY, 50 TOPUP, 52 PAY_FINE, 54 GET_BALANCE` (**chưa có handler**).
- Android chỉ cần hiểu ý nghĩa nghiệp vụ và mã lỗi đã được Backend ánh xạ; **không encode APDU**.
- Giới hạn dữ liệu chip Android nên validate sớm: họ tên ≤ 48 **byte** UTF‑8, lớp/khoa ≤ 32 byte, MSSV 12 byte ASCII, ảnh JPEG ≤ 3.072 byte, PIN 4–6 chữ số, PUK 8 chữ số.

## 12. Current Android Architecture (CURRENT)

- **Ngôn ngữ/UI:** Java 11 + XML Views + ViewBinding. Không Kotlin/Compose.
- **Mẫu:** Single Activity (`MainActivity`) + Navigation Component, **MVVM** (Fragment → ViewModel/LiveData → Repository interface).
- **Data:** `RepositoryProvider` (service locator) chọn Mock/Remote **theo module**: Auth (`REMOTE_AUTH`), Sinh viên (`REMOTE_STUDENTS`) và Đầu đọc ảo/Card Session (`REMOTE_CARD_SESSION`, M1: `CardSessionRepository` + `CardSessionLifecycle`) dùng REST thật (mặc định bật ở debug); Book có `RemoteBookRepository` (tắt, `USE_MOCK=true`, Backend chưa có API sách); Card/Loan/Wallet/Transaction/Recon luôn Mock. `RepositoryProvider.demoReaders()` giữ bộ bạn đọc mock cho luồng Phát hành thẻ (mô phỏng). Màn hình còn dùng mock hiển thị banner **"CHẾ ĐỘ MÔ PHỎNG"** (`MainActivity.REAL_DATA`).
- **Mock layer ("Chế độ Demo"):** `demo/MockBackend` (luật nghiệp vụ, PIN/PUK, token PIN 1 lần TTL 2 phút, counter, đối soát) + `demo/DemoDataStore` (HashMap trong RAM) + `DemoSeeder` + `repository/mock/*` (độ trễ giả qua `MockExecutor`).
- **Networking:** Retrofit 2.11 + Gson + OkHttp 3.14.9; `ApiClient` (timeout, `BasicAuthInterceptor`, không logging), `ApiConfig` (cờ module + `BuildConfig.API_BASE_URL`), `ApiEnvelope<T>{data,page,error}` khớp Backend, `repository/remote/RemoteCalls` (parse error body/fieldErrors → `Result{code,httpStatus,fieldErrors}`), `ApiService` (18 endpoint; 6 Auth/Student đã đối chiếu Backend). Network Security: cleartext chỉ debug + host local.

```
Fragment ─▶ ViewModel ─▶ RepositoryProvider ─┬─▶ RemoteAuthRepository / RemoteStudentRepository ─▶ Retrofit+OkHttp(Basic) ─▶ Spring Boot /api/v1
                                          ├─▶ Mock*Repository (Book, Card, Loan, Wallet, Tx, Recon) ─▶ MockBackend ─▶ DemoDataStore (RAM)
                                          └─(Book, USE_MOCK=false)─▶ RemoteBookRepository (path cũ, Backend chưa có)
```

## 13. Main Packages and Modules (`app/src/main/java/com/smartlibrary/app/`)

| Package | Vai trò |
|---|---|
| `MainActivity` | NavHost, 2 bottom nav, RoleGuard |
| `navigation/` | `RoleGuard` |
| `ui/auth` | Splash, Login |
| `ui/student/{dashboard,catalog,loans,card}` | Màn sinh viên |
| `ui/admin/{dashboard,card,loan,wallet,reader,book,transaction,reconciliation}` | Màn thủ thư (`reader` = độc giả/patron; Đầu đọc thẻ nằm ở `ui/admin/card/ReaderFragment`) |
| `ui/admin/WizardFragment` | Base cho 7 wizard (Issue, ChangePin, Puk, Renew, Borrow, Return, Finance) |
| `ui/common` | LoanDetail, TxDetail, Profile, Settings (dùng chung) |
| `ui/components` | PinPadView, PinSheet, Wizard, Steps, Dialogs, StateView, ListScreen, SmartCardView… |
| `viewmodel/` | 13 ViewModel |
| `repository/` | 8 interface + `RepositoryProvider`; `mock/`; `remote/` |
| `network/` | Retrofit client, config, envelope, service, DTO |
| `demo/` | Mock backend & dữ liệu mẫu (chỉ dùng cho Chế độ Demo) |
| `model/` | Domain model/enum (đang dùng luôn làm JSON response) |
| `utils/` | SessionManager, Fmt, Ui, Event, PhotoCompressor |

## 14. Navigation Architecture

- `res/navigation/nav_graph.xml`: 40 destination (2 PUBLIC, 7 USER, 27 ADMIN, 4 ANY), start = `splash`.
- Điều hướng bằng `BaseFragment.go(R.id.x, args(...))`; tham số qua Bundle (`id`, `card`, `loan`, `filter`, `mode`…). Không dùng Safe Args, không deep link.
- Bottom nav ẩn/hiện theo role trong `MainActivity`. Chi tiết: [`ANDROID_SCREEN_FLOW_MAP.md`](ANDROID_SCREEN_FLOW_MAP.md).

## 15. Coding Standards (áp dụng cho các lần phát triển sau)

- Giữ Java + XML, MVVM hiện có; không overengineering, không chuyển Kotlin/Compose.
- Fragment không gọi Retrofit trực tiếp; đi qua Repository → ViewModel.
- Một nơi duy nhất cho base URL/endpoint (`ApiConfig`/`ApiService`).
- Tách **API DTO** (request/response) khỏi model UI; mapper rõ ràng; không nhận/hiển thị hash, PIN, PUK.
- Mọi kết quả async là `Result<T>`; xử lý loading/success/error/empty/UNKNOWN rõ ràng; không hiển thị stacktrace.
- Không block main thread; không vòng lặp gọi API vô hạn; **không tự retry giao dịch ghi** khi kết quả chưa xác định.
- SRP, DRY; chỉ sửa trong phạm vi yêu cầu; không refactor diện rộng khi không được giao.
- Sau khi code: chạy `assembleDebug` + `testDebugUnitTest`, cập nhật `ANDROID_IMPLEMENTATION_STATUS.md` và các doc liên quan.

## 16. UI/UX Conventions

- Màu/typography theo design Claude Design (`design/prototype.dc.html` — bản cũ), token ở `res/values/colors.xml` (`sl_*`), `dimens.xml`, `styles.xml`.
- Admin màu navy (`sl_admin`), Student màu xanh lá (`sl_green_*`).
- Các khối UI dựng bằng helper Java: `Steps.note/section/caption/infoCard/entity/pinPad`, `Rows.add/mono`, `Entity.*`, `Pills.*`, `MenuRows.*`.
- Ghi chú theo tone: `Steps.Tone.GRAY/AMBER/RED/GREEN/BLUE`. Dữ liệu MySQL vs chip phải có nhãn nguồn (ví dụ "BACKEND · MYSQL", "JAVA CARD · GET_STATUS", "TRÊN THẺ · ĐỌC SAU XÁC THỰC PIN").
- Wizard nhiều bước (`ui/components/Wizard`), PIN nhập qua `PinPadView`/`PinSheet`, xác nhận qua `Dialogs.confirm`, lỗi có hiệu ứng `Ui.shake`.
- Ngôn ngữ giao diện: tiếng Việt.

## 17. Security Rules

- Không gửi APDU, không NFC/WebSocket tới thẻ, không chữ ký RSA/ECC, không signed permit.
- Không log/persist password, PIN, PUK (kể cả trong analytics/screenshot). Không lưu PIN/PUK vào field lâu hơn thời gian gửi request.
- Credential Basic: Keystore/EncryptedSharedPreferences hoặc chỉ giữ trong bộ nhớ; HTTPS ngoài môi trường demo localhost.
- Demo credentials (`demo/DemoCredentials`) **chỉ cho Chế độ Demo**; không được xem là cơ chế bảo mật thật. *CURRENT:* màn Login điền sẵn tài khoản demo, PUK/Renew hiển thị "PUK demo: 12345678" — phải gỡ khi tích hợp thật.
- Không tin role/studentId do client tự chọn; dùng `/auth/me` và endpoint `/me`.

## 18. Dependencies and Environment

| Mục | Giá trị |
|---|---|
| AGP | 8.13.2 · Gradle wrapper trong repo |
| compileSdk / targetSdk / minSdk | 36 / 36 / 24 |
| Java | source/target 11; build bằng JBR của Android Studio (`C:/Program Files/Android/Android Studio/jbr`) |
| Thư viện | appcompat 1.7.1, material 1.14.0, activity 1.13.0, constraintlayout 2.2.1, navigation 2.8.4, lifecycle 2.8.6, recyclerview 1.3.2, glide 4.16.0, retrofit 2.11.0 + converter-gson; test: junit 4.13.2, okhttp mockwebserver 3.14.9 |
| Lệnh build | `JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest` |
| Chế độ dữ liệu | Gradle property `smartlib.remoteAuth` / `smartlib.remoteStudents` / `smartlib.remoteCardSession` / `smartlib.remoteCardPin` / `smartlib.remoteCardIssue` / `smartlib.remoteUsers` / `smartlib.remoteCardPinChange` / `smartlib.remoteCardUnblock` / `smartlib.remoteCardProfile` / `smartlib.remoteCardPhoto` (mặc định `true`) → `BuildConfig.REMOTE_*`; `ApiConfig.USE_MOCK = true` cho module còn lại. Chế độ Demo hoàn toàn: `./gradlew -Psmartlib.remoteAuth=false assembleDebug` |
| Backend dev | `http://10.0.2.2:8080/` (ghi đè `-Psmartlib.debugApiUrl=...`); cleartext chỉ ở bản debug cho `10.0.2.2/localhost/127.0.0.1`. Release: `-Psmartlib.releaseApiUrl=https://...` (bắt buộc HTTPS) |
| Backend source | `C:\Users\Acer\IdeaProjects\SmartLibrary` (Spring Boot, chỉ đọc để đối chiếu; không sửa) |

## 19. Roadmap (tóm tắt — chi tiết ở `ANDROID_INITIAL_AUDIT.md` §12)

1. **Phase 0 – Contract:** chốt path `/api/v1`, envelope, DTO, mã lỗi, mô hình card-session với Backend.
2. **Phase 1 – Foundation:** ✅ code xong 03/12/2026 (chưa chạy Backend thật) — Basic Auth (`/auth/me`, interceptor, credential RAM), role từ server, Student profile (`/students/me`) & student CRUD qua REST. Báo cáo: `ANDROID_PHASE1_IMPLEMENTATION_REPORT.md`.
3. **Phase 2 – Smart Card Core:** card-session, GET_STATUS, ISSUE_CARD, VERIFY_PIN, GET/SET_INFO, CHANGE_PIN/UNBLOCK, GET/SET_PHOTO.
4. **Phase 3 – Library:** books/copies/loans, borrow/return (sau khi Applet có handler).
5. **Phase 4 – Wallet & Reconciliation:** topup/pay-fine/balance/receipts/history/reconciliation/revocation.
6. **Phase 5 – Integration & Testing:** end-to-end Android → Backend → Applet, multi-card, demo.

Giữ lớp Mock làm "Chế độ Demo" phía sau cờ `USE_MOCK` / `smartlib.remote*=false`.

## 20. Known Risks and Open Decisions

- Luật nghiệp vụ đang nằm trong `MockBackend` trên Android → khi tích hợp, Backend là nguồn sự thật.
- Hợp đồng API Android hiện tại **lệch** Master Spec (path, auth, envelope, token PIN vs session). Xem `ANDROID_API_INVENTORY.md` §5.
- `CardStatus` của Android gộp 3 trạng thái mà spec yêu cầu tách (`users.status` / `cards.management_status` / `cards.applet_state`) + EXPIRED.
- GET_STATUS hiện nhận về toàn bộ `SmartCard` (UI chỉ ẩn).
- Thiếu: U10 Đổi PIN phía SV, A04 khóa tài khoản, C05 đọc ảnh từ thẻ.
- Open decisions của toàn hệ thống: Master Spec §14 (OD-01…OD-12); câu hỏi riêng Android: `ANDROID_INITIAL_AUDIT.md` §11.3.
