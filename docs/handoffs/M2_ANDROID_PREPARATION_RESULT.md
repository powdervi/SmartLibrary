# M2A — ANDROID: CARD ISSUANCE & PROTECTED PROFILE PREPARATION

> **Ngày:** 2026-12-03. **Tác giả:** Android Agent. **Nhánh:** `feature/m1-android-backend-integration`.
> **Kết luận:** E2E-02/E2E-03 đã sửa trong code. UI và logic phát hành thẻ, PUK một lần, VERIFY_PIN → hồ sơ bảo vệ đã **chuẩn bị**. Phần REST (DTO/Retrofit/MockWebServer) **CHỜ HỢP ĐỒNG**: Backend chưa có `REST_API_CONTRACT_M2_DRAFT.md`.
> **Không** gửi ISSUE_CARD hay VERIFY_PIN thật, **không** dùng Virtual Reader, **không** chạy Emulator lượt này. **Không có E2E PASS** cho M2.

## 1. Đầu vào đã đọc

| Tài liệu | Ghi chú |
|---|---|
| `M1_ANDROID_REAL_E2E_RESULT.md`, `M1_ANDROID_FINAL_RETEST.md` | M1 PASS; E2E-02, E2E-03 còn mở |
| `SMART_LIBRARY_MASTER_SPEC_v1_0.md` §3.1–3.2, §5.3, §6.4–6.5, §9.2–9.3, Phụ lục A §3.1–3.2 | PIN 4–6 số, PUK 8 số; trước PIN chỉ GET_STATUS; ISSUE_CARD 131B; Profile 100B (MSSV 12B ASCII, họ tên 48B UTF-8, lớp 32B UTF-8, ngày BCD) |
| Backend `docs/contracts/` | **Chỉ có** `REST_API_CONTRACT_CURRENT.md` (11:18, M1). **Không có** `REST_API_CONTRACT_M2_DRAFT.md`. Backend HEAD `ab5b207` (P0 PC/SC), chưa có endpoint ISSUE_CARD/VERIFY_PIN/GET_INFO |

## 2. Sửa lỗi từ M1

| ID | Sửa | File |
|---|---|---|
| **E2E-02** | Chú thích Demo (chứa PIN/PUK mẫu) trên màn Đăng nhập **mặc định `gone`** trong layout, chỉ `VISIBLE` khi Chế độ Demo (`!REMOTE_AUTH`). Nếu có lỗi thì chú thích bị ẩn, không lộ ra (fail-closed) | `res/layout/fragment_login.xml` (`@+id/login_demo_note`), `ui/auth/LoginFragment` |
| **E2E-03** | Footer "Đầu đọc ảo — Chế độ Demo…" trên Reader **mặc định `gone`**, chỉ hiện khi Demo | `res/layout/fragment_reader.xml` (`@+id/reader_demo_note`), `ReaderFragment.onViewCreated` |

Kiểm chứng: build Remote và Demo đều biên dịch. **Chưa** chụp lại trên Emulator (§6).

## 3. Screen/UI đã hoàn thành

| # | Màn / khối | Trạng thái | Mô tả |
|---|---|---|---|
| 1 | **Phát hành thẻ Remote** `ui/admin/card/RemoteIssueCardFragment` (nav `remoteIssueCard`, arg `id`) | UI READY · **chờ hợp đồng** | Luồng **Hồ sơ bạn đọc → nút "Phát hành thẻ"** → (1) Sinh viên: hồ sơ từ `GET /students/{id}` thật, cảnh báo độ dài byte → (2) Đầu đọc & thẻ trắng: dùng Card Session đang mở (M1), chỉ cho tiếp tục khi `appletState=BLANK`, nút "Mở Đầu đọc"; chọn hạn 1/2/4 năm → (3) PIN ban đầu: nhập 2 lần, giữ `char[]`, xoá sau dùng → (4) Xác nhận: tóm tắt, lỗi chặn/cảnh báo; **nút "Phát hành thẻ · chờ API M2" bị khoá** vì `RepositoryProvider.cardIssue()==null` → (5) Kết quả: thành công (CardID/CardUID/status + PUK một lần), **UNKNOWN → không gửi lại, chuyển Đầu đọc/Đối soát**, lỗi → mã lỗi Backend. Gửi tối đa một lần (`submitted`) |
| 2 | Nút "Phát hành thẻ" trong `PatronDetailFragment` (Remote) | READY | Thay ghi chú Phase 1 cũ |
| 3 | **PUK hiển thị một lần** `ui/components/PukOnce` | READY (Demo chạy được) | PUK chữ lớn, nhóm 4-4; cảnh báo lưu phiếu niêm phong/không chụp/không gửi; phải tích "Tôi đã ghi PUK…" rồi "Ẩn PUK" → `OneTimeSecret.wipe()`, không xem lại. Bật **FLAG_SECURE** trong lúc hiện; TextView `saveEnabled=false`, không chọn/sao chép, không autofill. Rời màn hình → `dispose()` xoá PUK |
| 4 | Wizard phát hành **Demo** `IssueCardFragment` | Đổi hành vi | Bỏ "chạm để hiện PUK" ở bước PIN/PUK và bỏ PUK trong bước Xem lại; PUK chỉ hiện **một lần** ở bước Hoàn tất qua `PukOnce`. PIN/PUK xoá khi rời màn hình |
| 5 | **Xác thực PIN & hồ sơ bảo vệ** trong Reader Remote (`ReaderFragment.remoteProtected`) | UI READY · **chờ hợp đồng** | Trước VERIFY_PIN chỉ hiện GET_STATUS (CardUID/CardID, appletState, lượt thử PIN/PUK) + tra MySQL như M1. Theo pha của `CardPinGate`: **UNAVAILABLE (hiện tại)** → nút "Xác thực PIN · chờ API Backend M2" bị khoá; LOCKED → bàn phím PIN + "Còn n/3 lần thử"; VERIFYING/LOADING → trạng thái chờ; VERIFIED (đọc hồ sơ lỗi) → "Đọc lại hồ sơ" (không gửi lại VERIFY_PIN); BLOCKED → "cần mở khoá bằng PUK"; UNLOCKED → khối "JAVA CARD · GET_INFO (sau VERIFY_PIN)" (MSSV, họ tên, ngày sinh, lớp/khoa, hạn thẻ) + **FLAG_SECURE** khi đang hiện |
| 6 | `ui/components/SecureScreen` | READY | FLAG_SECURE có đếm tham chiếu (PUK, hồ sơ bảo vệ) |

## 4. Logic/model (thuần Java, có unit test)

| Lớp | Vai trò |
|---|---|
| `viewmodel/IssueCardDraft` | Kiểm tra trước phát hành: có sinh viên; MSSV ASCII ≤ 12 byte (**chặn**); phiên CONNECTED + thẻ **BLANK**; PIN 4–6 số, nhập lại khớp. **Cảnh báo** (không chặn, Spec: Backend cắt theo byte): họ tên > 48 byte UTF-8, lớp/khoa > 32 byte, thiếu ngày sinh. `build()` → `Command{studentId, sessionId, expiresOn, pin char[]}` có `wipe()`; `toString()` che PIN |
| `viewmodel/CardPinGate` | Cổng dữ liệu bảo vệ theo phiên: chỉ hồ sơ khi UNLOCKED; VERIFY_PIN đúng → tự GET_INFO; sai PIN giữ LOCKED + tries, **không tự gửi lại**; tries=0/PIN_BLOCKED → BLOCKED; đổi/đóng phiên → xoá hồ sơ; callback trễ bị bỏ; lỗi phiên (404/5xx) → báo ViewModel bỏ phiên; xoá mảng PIN của người gọi |
| `ReaderDeviceViewModel` | Giữ `CardPinGate` (Remote), bind theo phiên CONNECTED, xoá khi rút thẻ/lỗi/đăng xuất (qua `syncRemote`) |
| `model/OneTimeSecret` | Giá trị bí mật `char[]`, `wipe()` ghi đè, `toString()` = `[REDACTED]`, không Parcelable |
| `model/ProtectedProfile`, `model/IssuedCard` | Model miền (theo Spec §6.5 / Profile 100B). `toString()` hồ sơ che dữ liệu |
| `repository/CardIssueRepository`, `repository/CardPinRepository` | Interface phía Android. **Chưa có bản Remote**; `RepositoryProvider.cardIssue()/cardPin()` trả `null` |

## 5. DTO/API

| Hạng mục | Trạng thái |
|---|---|
| DTO `network/dto/*` cho ISSUE_CARD, VERIFY_PIN, GET_INFO | **KHÔNG TẠO, chờ hợp đồng.** Spec §6.4–6.5 mới là ĐỀ XUẤT |
| `ApiService` (Retrofit) | **Không đổi** |
| MockWebServer test cho M2 | **Không có.** Không tự tạo JSON trái với Backend |
| Unit test với repository giả | `CardPinGateTest` (14), `IssueCardDraftTest` (9, gồm `OneTimeSecret`). Đây là kiểm thử logic Android, **không phải** kiểm thử hợp đồng REST |
| Basic Auth, CredentialStore, CardSessionLifecycle | Giữ nguyên. Không thêm APDU/NFC |

### 5.1 Câu hỏi cần Backend chốt trong `REST_API_CONTRACT_M2_DRAFT.md`

1. **Nguồn PUK:** Spec §9.3 nói "Admin nhập PIN/PUK ban đầu"; yêu cầu M2A nói "hiển thị PUK một lần" (hệ thống sinh). Nếu Backend sinh PUK, response `POST /cards/issue` có trả PUK một lần không? Android đã sẵn sàng cả hai cách (`IssuedCard.puk` nullable).
2. **Body `POST /cards/issue`:** `studentId`, `sessionId` (phiên đang mở), `initialPin`, `expiresOn`; `cardUid`/CardID do ai sinh; `policy` mặc định hay client gửi; `idempotencyKey`.
3. **Kết quả không xác định:** HTTP/`error.code` nào nghĩa là UNKNOWN (để Android không gửi lại và chuyển đối soát)?
4. **VERIFY_PIN:** response khi sai PIN (HTTP, `error.code`, có `pinTriesLeft` không), khi bị khoá (`PIN_BLOCKED`?), và VERIFY_PIN có làm thay đổi `idleExpiresAt` không.
5. **GET_INFO `/profile`:** tên field, định dạng ngày (ISO `yyyy-MM-dd`?), lỗi khi chưa xác thực (`6982` → mã gì?).
6. Hồ sơ đã xác thực có bị xoá sau `GET status` hay không (Backend không SELECT lại, theo `M1_BACKEND_PCSC_SESSION_FIX_RESULT.md` §5).

## 6. Build & test (chạy thật, 03/12 ~17:00)

| Lệnh | Kết quả |
|---|---|
| `JAVA_HOME=".../jbr" ./gradlew assembleDebug testDebugUnitTest --rerun-tasks` | **EXIT 0**; unit test **96/96 PASS**: LibraryRules 6, BasicAuthInterceptor 4, RemoteAuth 12, RemoteCardSession 17, RemoteStudent 15, FmtIso 2, **CardPinGate 14**, CardSessionLifecycle 17, **IssueCardDraft 9** |
| `./gradlew -Psmartlib.remoteAuth=false compileDebugJavaWithJavac` (Demo) | **EXIT 0** |
| `./gradlew assembleDebug` (Remote, sau khi build Demo) | **EXIT 0** — `app-debug.apk` 17:04 |
| `lintDebug` | **Không chạy** (RAM) |
| Emulator UI (E2E-02/03, màn mới) | **NOT_RUN**: host còn **431 MB** RAM trống (lần trước Emulator ANR ở khoảng 500 MB). Không bật Emulator theo quy tắc RAM |
| Real Backend M2 | **NOT_RUN**: chưa có API. Không dùng Virtual Reader |

## 7. Trạng thái nhãn

| Chức năng | Nhãn |
|---|---|
| E2E-02, E2E-03 | Đã sửa trong code · **chưa xác minh Emulator** |
| Phát hành thẻ Remote | **UI READY — BLOCKED (chờ hợp đồng M2)** |
| VERIFY_PIN / hồ sơ bảo vệ Remote | **UI READY — BLOCKED (chờ hợp đồng M2)** |
| PUK một lần | IMPLEMENTED (Demo) · Remote chờ hợp đồng |
| Phát hành/PIN/PUK Chế độ Demo | MOCK (như trước) |

## 8. Blockers / việc tiếp theo

| # | Blocker | Chủ |
|---|---|---|
| 1 | Chưa có `REST_API_CONTRACT_M2_DRAFT.md` (ISSUE_CARD, VERIFY_PIN, GET_INFO) + 6 câu hỏi §5.1 | Backend Agent |
| 2 | Applet: ISSUE_CARD/VERIFY_PIN/GET_INFO cần kiểm thật trên JCIDE; thẻ test hiện BLANK, phát hành là thao tác **không hoàn tác** → cần Project Lead chỉ định thẻ test và thời điểm dùng reader | Applet Agent / Project Lead |
| 3 | Sau khi có hợp đồng: thêm DTO + `ApiService` + `RemoteCardIssueRepository`/`RemoteCardPinRepository` + MockWebServer test từ JSON Backend, rồi bật ở `RepositoryProvider` (cờ Gradle riêng, ví dụ `smartlib.remoteCardM2`) | Android |
| 4 | Xác minh E2E-02/03 và màn mới trên Emulator khi có đủ RAM | Android / người dùng (đóng Android Studio) |
| 5 | Các màn Demo khác vẫn hiện gợi ý "PIN demo/PUK demo" trong wizard mock (`WizardFragment.pinStep`, `PukFragment`) — chỉ ở luồng MOCK có banner mô phỏng; cân nhắc ẩn khi `REMOTE_AUTH=true` | Android (thấp) |
| 6 | Danh sách thẻ của sinh viên (`GET /students/{id}/cards`, đã có ở Backend) chưa tích hợp vào Hồ sơ bạn đọc | Android (M2) |
