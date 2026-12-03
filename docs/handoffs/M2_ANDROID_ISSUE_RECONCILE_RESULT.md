# M2A FINAL — ANDROID: APPROVED CONTRACT, ISSUE_CARD & RECONCILE

> **Ngày:** 2026-12-03. **Tác giả:** Android Agent. **Nhánh:** `feature/m2a-android-card-issuance-prep` (local, không push).
> **Kết luận:** Android đã tích hợp `POST /api/v1/cards/issue` và `POST /api/v1/cards/operations/{operationId}/reconcile` theo **REST M2 v1.0 APPROVED / FROZEN** (Backend `6ca55a2`). VERIFY_PIN/GET_INFO đã đối chiếu lại và không đổi.
> **Trạng thái:** **IMPLEMENTED — UNVERIFIED REAL BACKEND.** Chỉ có MockWebServer và unit test.
> - **REAL BACKEND INTEGRATED: CHƯA.**
> - **E2E VERIFIED: CHƯA.**
> - Lượt này không dùng JCIDE, không gửi ISSUE_CARD thật, không reset Simulator, không sửa Backend/Applet.

## 1. Contract version đã dùng

| Nguồn (READ-ONLY) | Phiên bản |
|---|---|
| `SmartLibrary/docs/contracts/REST_API_CONTRACT_M2_APPROVED.md` | **M2 v1.0 — APPROVED / FROZEN** (M2-D1…D13). DRAFT **không** dùng làm nguồn |
| `SmartLibrary/docs/handoffs/M2_BACKEND_CONTRACT_FREEZE_RESULT.md` | §5 hướng dẫn Android (DTO, Retrofit, bảng xử lý kết quả) |
| Source Backend `git` @ **`6ca55a2`** | `card/issue/{IssueCardRequest, IssueCardResponse, ReconcileIssueRequest, CardIssueController, CardIssueService}`, `exception/ErrorCode` |

### 1.1 VERIFY_PIN / GET_INFO so với APPROVED (Task 1.1–1.2)

`git diff 9c5f591 6ca55a2 -- src/main` cho thấy:
- **không có thay đổi** nào trong `cardgateway/dto` (`VerifyPinResponse`, `CardProfileResponse`), `cardgateway/session` hay `CardSessionController`;
- `ErrorCode` chỉ **bỏ** `RECONCILIATION_CONFIRMATION_REQUIRED` (thuộc reconcile của DRAFT). Mọi mã PIN và HTTP status đều giữ nguyên: `CARD_PIN_INCORRECT` 422, `CARD_PIN_BLOCKED`/`CARD_NOT_ISSUED`/`CARD_DESTROYED`/`CARD_PIN_NOT_VERIFIED` 409;
- `error.details` giữ nguyên (`ApiError.details`, bỏ khi rỗng).

→ DTO Android của VERIFY_PIN/GET_INFO (commit `ac16fbe`) **khớp APPROVED**, không cần sửa. Contract §10 C-13 cũng ghi "không đổi".

## 2. Master Spec đã đồng bộ (Task 1.3)

| Việc | Kết quả |
|---|---|
| Sao chép **nguyên văn** `SmartLibrary/docs/spec/SMART_LIBRARY_MASTER_SPEC_v1_1.md` → repo Android `SMART_LIBRARY_MASTER_SPEC_v1_1.md` | sha256 `2dcc249f305cfe43cc081cd48b20cc9381a7c316c1fc9cd7a14e813c998e7aba`, khớp bản Backend |
| Kiểm v1.1 ⊇ v1.0 | `diff` với `SMART_LIBRARY_MASTER_SPEC_v1_0.md` của repo Android: **0 dòng bị xoá, 67 dòng thêm** (header v1.1, 9 khối `[M2 v1.1 — ĐÃ DUYỆT]`, §16 Change Log) |
| Lịch sử v1.0 | `SMART_LIBRARY_MASTER_SPEC_v1_0.md` **giữ nguyên, không sửa** |
| Tham chiếu | `AGENTS.md` mục 5 và `docs/ANDROID_PROJECT_CONTEXT.md` trỏ sang v1.1; ghi rõ v1.0 chỉ là lịch sử, REST M2 theo contract APPROVED |

Việc này gỡ blocker B-3 trong báo cáo freeze của Backend, phần Android.

## 3. DTO, Retrofit, Repository mới

| File | Nội dung |
|---|---|
| `network/dto/IssueBody` (mới) | Body §1.1 `{idempotencyKey, sessionId, studentId, pin, puk, expiresOn}`. PIN/PUK chép thẳng từ `char[]` vào một mảng byte đúng kích thước (không qua `String`/Gson/bộ đệm trung gian); trường không bí mật escape bằng Gson. `wipe()`; **`isOneShot()=true`** nên OkHttp không gửi lại ngầm; `toString` che. **Không** có `cardUid`/`policy` |
| `network/dto/IssueCardResponse` (mới) | Khớp record Backend §1.3, gồm `chip` nullable. **Không** có `puk`/`pukDelivery`/`truncatedFields` |
| `network/dto/ReconcileIssueRequest` (mới) | Chỉ `sessionId`; **không** có `sameCardConfirmed` |
| `network/ApiService` | `issueCard(RequestBody)` → `POST api/v1/cards/issue`; `reconcileIssue(long operationId, ReconcileIssueRequest)` → `POST api/v1/cards/operations/{operationId}/reconcile` |
| `model/IssuedCard` (viết lại) | `operationId, operationStatus, cardId, cardUid, studentId, issuanceStatus, managementStatus, expiresOn, issuedAt, replayed, chip`. Bỏ trường `puk` của bản chuẩn bị |
| `repository/CardIssueRepository` | `issue(key, sessionId, studentId, char[] pin, char[] puk, expiresOn, cb)`, `reconcile(operationId, sessionId, cb)`. Mỗi lần gọi đúng một HTTP request |
| `repository/remote/RemoteCardIssueRepository` (mới) | Gọi qua `RemoteCalls` (401 → hết phiên đăng nhập); xoá body khi xong. **Không** xoá mảng của người gọi, vì `IssueFlow` giữ mảng để retry cùng body. PIN/PUK sai định dạng → lỗi cục bộ, 0 request |
| `repository/remote/RemoteCalls` | Thông điệp tiếng Việt cho 8 mã M2 mới; `longDetail` (`operationId`/`cardId`), `stringDetail` (`observedState`/`sw`/`failureReason`) |
| `viewmodel/IssueCardDraft` (viết lại) | Validation §1.1/§6, chi tiết ở §3.1 |
| `viewmodel/IssueFlow` (mới) | Máy trạng thái một lần phát hành, chi tiết ở §3.2 |
| `viewmodel/IssueRegistry` (mới) | Các flow trong RAM của tiến trình. Một sinh viên tối đa một flow chưa kết thúc; toàn app tối đa một ISSUE/reconcile đang chạy; `wipeSecrets()` khi đăng xuất hoặc hết phiên (gọi từ `SessionManager.end/expire`) |
| `viewmodel/PendingIssueStore` + `utils/PrefsPendingIssueStore` (mới) | Dấu vết **không bí mật** `studentId → idempotencyKey|operationId` (SharedPreferences riêng). Ghi trước khi gửi, xoá khi có kết quả cuối. **Không** lưu PIN/PUK |
| `RepositoryProvider.cardIssue()`, `ApiConfig.REMOTE_CARD_ISSUE`, `app/build.gradle.kts` | Cờ mới **`smartlib.remoteCardIssue`** (mặc định `true`, cần `remoteCardSession`) |

### 3.1 Validation trước khi gửi (Task 2)

Cùng quy tắc với Backend `IssueProfiles`/`CardIssueService`. Backend vẫn là nơi quyết định cuối.

| Trường | Quy tắc Android |
|---|---|
| MSSV | ASCII in được `0x21–0x7E`, 1–12 ký tự (sửa: trước đây cho phép khoảng trắng) |
| Họ tên | bắt buộc, không có U+0000; đo byte UTF-8 **sau NFC** ≤ 48 → nếu vượt thì **chặn**, không cắt (trước đây chỉ cảnh báo "sẽ bị cắt") |
| Lớp/Khoa | tuỳ chọn; NFC ≤ 32 byte, không có U+0000 → nếu vượt thì chặn |
| Ngày sinh | **bắt buộc**, `yyyy-MM-dd` hợp lệ (không lenient), từ `1900-01-01` tới hôm nay |
| `expiresOn` | sau hôm nay và ≤ hôm nay + 10 năm; "hôm nay" theo **Asia/Ho_Chi_Minh** (`Calendar` + `TimeZone`, vì minSdk 24 không có `java.time`). UI chọn 1/2/4 năm tính từ hôm nay giờ Việt Nam |
| PIN | 4–6 chữ số, sinh viên nhập hai lần cho khớp (`char[]`) |
| PUK | 8 chữ số, `SecureRandom`, sinh trong `IssueFlow` |
| CardID | **Không gửi**; Backend sinh |

### 3.2 Idempotency và UNKNOWN (Task 3–4) — `IssueFlow`

| Trạng thái | Khi nào | Được làm gì |
|---|---|---|
| `READY` | Tạo flow ở bước PUK: sinh **một lần** `idempotencyKey` (UUID) và PUK | Gửi **chỉ khi** thủ thư đã xác nhận lưu PUK. Huỷ (quay lại bước PIN, rời màn hình) → xoá PIN/PUK |
| `SENDING` | Đang có request | Chặn gửi thêm (`IssueRegistry.send` từ chối khi có bất kỳ ISSUE/reconcile nào đang chạy) |
| `RETRY_SAME` | `NETWORK`, phản hồi hỏng, 5xx không rõ, `CARD_OPERATION_IN_PROGRESS`, `CARD_READER_BUSY`, `DATA_CONFLICT` | **Không tự retry.** Nút "Gửi lại yêu cầu cũ" gửi **cùng key, cùng PIN/PUK, cùng sessionId/studentId/expiresOn**. Không sinh key/PUK mới; không cho bắt đầu lần phát hành mới cho sinh viên này. Backend tra journal theo key **trước** khi kiểm phiên (đọc `CardIssueService.issue`), nên retry vẫn đúng kể cả khi phiên cũ đã mất |
| `UNKNOWN` | 502 `CARD_OPERATION_UNKNOWN` (lưu `details.operationId`) | Khoá phát hành lại; xoá PIN/PUK (không bao giờ gửi lại ISSUE). Chỉ còn **đối soát** qua phiên mới trên cùng thẻ. `operationId` lưu cả trong dấu vết bền |
| `RECONCILING` | `POST …/reconcile {sessionId}` | 200 → `SUCCEEDED` (`RECONCILED`). 409 `CARD_MISMATCH` (`observedState` BLANK hoặc thẻ khác), lỗi phiên, lỗi mạng → **vẫn UNKNOWN**, không phát hành lần hai. 422 `CARD_OPERATION_FAILED` → `FAILED` (journal xác nhận chưa ghi) |
| `UNVERIFIED` | Mất PIN/PUK khi chưa có kết quả cuối (đăng xuất, app bị đóng), hoặc UNKNOWN thiếu `operationId` | **Không tạo ISSUE mới.** "Kiểm tra thẻ": nếu GET_STATUS cho thấy thẻ không BLANK và Backend gắn đúng `studentId` → coi là đã phát hành. Nếu thẻ BLANK → chỉ khi đó mới hiện "Bỏ khoá cục bộ" (có hộp xác nhận); Backend vẫn chặn bằng `STUDENT_ALREADY_HAS_CARD` nếu operation cũ còn giữ suất |
| `SUCCEEDED` | 201, 200 `replayed`, reconcile 200, hoặc kiểm GET_STATUS khớp | Xoá PIN/PUK và dấu vết. Nhắc: PUK của thẻ là PUK thủ thư đã lưu |
| `FAILED` | Các lỗi §1.4 "không áp dụng lên thẻ": 400/404/403/401, `CARD_PROFILE_NOT_ENCODABLE`, `STUDENT_ALREADY_HAS_CARD`, `CARD_NOT_BLANK`, `IDEMPOTENCY_KEY_REUSED`, `CARD_COMMAND_REJECTED`, `CARD_COMMUNICATION_FAILED`/`TIMEOUT`/`READER_UNAVAILABLE` (NOT_SENT), `CARD_OPERATION_FAILED` | Xoá PIN/PUK và dấu vết. "Phát hành lần mới" = flow mới với **key mới, PUK mới**, thủ thư xác nhận lại |

Đăng xuất hoặc 401 toàn cục → `IssueRegistry.wipeSecrets()`. Flow `READY` bị bỏ; flow `RETRY_SAME` chuyển `UNVERIFIED`; flow đang `SENDING` sẽ được phản hồi trễ quyết định trạng thái.

## 4. UI / flow đã cập nhật (Task 5)

`RemoteIssueCardFragment` có 6 bước: **Sinh viên → Đầu đọc & thẻ trắng (+ hạn thẻ) → PIN sinh viên → PUK của thủ thư → Xác nhận → Kết quả**.

- **Sinh viên:** hiện dung lượng byte trên thẻ; mọi lỗi hồ sơ (DOB, quá 48/32 byte, MSSV) chặn tiến tiếp kèm hướng dẫn sửa hồ sơ, không cắt.
- **Đầu đọc:** chỉ chấp nhận phiên CONNECTED có thẻ `BLANK`. Ghi chú "CardID do Backend sinh". Hạn thẻ tính theo giờ Việt Nam.
- **PIN:** "Sinh viên tự đặt PIN · Thủ thư không hỏi, không ghi lại PIN".
- **PUK của thủ thư:**
  - Dùng `PukOnce`: FLAG_SECURE, không cho chọn hay sao chép, không lưu trạng thái.
  - Bắt buộc tích "Tôi đã ghi PUK…" và bấm "Ẩn PUK" mới mở nút Tiếp tục. Sau đó PUK không hiển thị lại.
  - Hiển thị bằng bản sao `OneTimeSecret`; bản gốc nằm trong `IssueFlow` để retry.
  - Ghi chú "PUK thuộc quyền quản lý của thủ thư, dùng để UNBLOCK và gia hạn về sau".
- **Xác nhận:** nếu phiên đầu đọc đã đổi hoặc thẻ không còn BLANK → khoá nút, yêu cầu làm lại từ bước PIN (flow chưa gửi bị huỷ).
- **Kết quả:** hiển thị theo trạng thái (§3.2) kèm mã giao dịch, operationId và số lần gửi. Lỗi hiện theo `fieldErrors[].field` (nhãn tiếng Việt, không dùng thông điệp thô như `"must be 8-8 digits"`, theo B-7). UNKNOWN không còn chuyển sang màn Đối soát mock mà dùng reconcile REST thật.
- **Vào lại wizard** cho sinh viên đang có lần phát hành chưa kết thúc (RAM hoặc dấu vết sau khi app bị đóng) → vào thẳng màn Kết quả. Không thể bắt đầu lần mới.
- **Rời màn hình:** flow chưa gửi bị huỷ và xoá bí mật; flow đã gửi được giữ trong `IssueRegistry`.

**Quy tắc giữ nguyên:**
- **Trước VERIFY_PIN:** `ReaderFragment` chỉ hiện trạng thái chip, CardUID, lượt thử và mã số `cardId`/`studentId` do Backend trả. Không hiện tên, MSSV, số dư, tiền phạt hay số sách. Không gọi GET_INFO trước PIN. M2 chưa có API tra tên theo CardID, nên tên/MSSV trước PIN **chưa hiển thị**.
- **Eject / mất phiên** xoá hồ sơ bảo vệ (từ lượt VERIFY_PIN).
- **Gia hạn bằng PUK** và **ảnh chip ≤ 3072 byte:** không thuộc M2, chưa đổi; ghi nhận cho milestone sau.

## 5. HTTP cases và kết quả test (Task 6)

### 5.1 MockWebServer — `RemoteCardIssueRepositoryTest` (19 test, JSON lấy từ contract APPROVED §1–2)

| # | Case | Kỳ vọng Android | KQ |
|---|---|---|---|
| 1 | 201 `SUCCEEDED` + `chip` | Parse đủ 11 trường. Request: `POST /api/v1/cards/issue`, Basic ADMIN, JSON đúng **6 trường**, `pin`/`puk` là chuỗi, không có `cardUid`/`policy` | PASS |
| 2 | 201 | Mảng PIN/PUK của người gọi **không** bị xoá (để retry cùng body) | PASS |
| 3 | 200 `replayed=true`, `chip=null` | `replayed`, `chip` null | PASS |
| 4 | 201 kèm `puk`/`pukDelivery`/`truncatedFields` (giả lập Backend sai hợp đồng) | Bị bỏ qua; model `IssuedCard` không có trường nào chứa "puk" | PASS |
| 5 | 400 `VALIDATION_FAILED` `fieldErrors[puk, expiresOn]` | `fieldErrors`; message/details/toString không chứa PIN/PUK | PASS |
| 6 | 422 `CARD_PROFILE_NOT_ENCODABLE` (fullName, classDepartment, dateOfBirth) | 3 `fieldErrors` | PASS |
| 7 | 409 `STUDENT_ALREADY_HAS_CARD`, `CARD_NOT_BLANK` (không details / có `sw=6985` + operationId), `IDEMPOTENCY_KEY_REUSED`, `CARD_OPERATION_IN_PROGRESS` | code, `details` | PASS |
| 8 | 502 `CARD_COMMAND_REJECTED` (`sw`, operationId); 504 `CARD_TIMEOUT` | code, status, operationId | PASS |
| 9 | 502 `CARD_OPERATION_UNKNOWN` `{operationId:122, cardId:229}` | Đọc `operationId`/`cardId`; **1 request**; không lộ bí mật | PASS |
| 10 | 422 `CARD_OPERATION_FAILED` `failureReason: NOT_SENT:…` | `failureReason` | PASS |
| 11 | 403 / 401 | 403 không làm hết phiên đăng nhập; 401 có | PASS |
| 12 | Ngắt kết nối sau khi nhận request (xếp sẵn 201 cho request thứ 2) | `NETWORK`, **đúng 1 request** (không retry ngầm) | PASS |
| 13 | PIN `12a4` / PUK 7 số | Lỗi cục bộ, **0 request** | PASS |
| 14 | `IssueBody` | `toString` che; one-shot; sau `wipe()` không còn PIN/PUK | PASS |
| 15 | Reconcile 200 `RECONCILED` | Path `/api/v1/cards/operations/122/reconcile`; body **chỉ** `{sessionId}`, không `sameCardConfirmed` | PASS |
| 16 | Reconcile 409 `CARD_MISMATCH` `observedState` BLANK / ACTIVE | `observedState` | PASS |
| 17 | Reconcile 422 `CARD_OPERATION_FAILED`, 404 `CARD_OPERATION_NOT_FOUND`, 404 `CARD_SESSION_NOT_FOUND`, 403 | code/status | PASS |
| 18 | **`IssueFlow` + HTTP:** lần 1 ngắt kết nối → `RETRY_SAME` (1 request); người dùng gửi lại → 200 replay | Body lần 2 **giống hệt byte** lần 1 (cùng key, cùng PIN/PUK); sau đó PIN/PUK bị xoá | PASS |
| 19 | Repository implement interface | — | PASS |

### 5.2 Unit — `IssueFlowTest` (21) và `IssueCardDraftTest` (17)

**`IssueFlowTest`:**
- PUK 8 số, key UUID khớp regex `^[A-Za-z0-9._:-]{8,80}$`.
- Không gửi khi chưa xác nhận PUK; PUK không hiển thị lại sau khi xác nhận.
- 201 → xoá bí mật và dấu vết; dấu vết được ghi trước khi gửi.
- **Gửi hai lần khi đang SENDING bị chặn**; sinh viên khác cũng không gửi được khi đang có ISSUE chạy.
- Lỗi mạng → **không tự retry**; retry thủ công gửi body giống hệt → 200 replay.
- **500 / IN_PROGRESS → retry ba lần vẫn cùng key, cùng PUK**; không bắt đầu được lần mới.
- UNKNOWN → khoá, giữ `operationId`, 1 request, không `start` mới.
- Reconcile:
  - 200 → thành công;
  - `CARD_MISMATCH` BLANK/ACTIVE và lỗi mạng → vẫn UNKNOWN, ISSUE chỉ 1 lần;
  - `CARD_OPERATION_FAILED` → giải phóng, flow mới có key mới.
- 13 lỗi "chắc chắn không áp dụng" → FAILED, xoá bí mật; lần mới có key **và** PUK mới.
- Bảng phân loại uncertain.
- Huỷ trước khi gửi → xoá bí mật.
- Đăng xuất khi đang RETRY_SAME → UNVERIFIED, không gửi lại; phản hồi trễ sau đăng xuất vẫn chốt đúng.
- **App khởi động lại:**
  - dấu vết không có operationId → UNVERIFIED, không `start` được; thẻ BLANK → chỉ bỏ khoá chủ động;
  - thẻ ACTIVE gắn đúng sinh viên → xác minh đã phát hành;
  - dấu vết có operationId → UNKNOWN, đối soát được.
- UNKNOWN thiếu operationId → UNVERIFIED.

**`IssueCardDraftTest`:**
- Đồng hồ cố định 2026-12-03T17:30Z: hôm nay theo ICT là **2026-12-04** trong khi UTC vẫn là 12-03.
- `expiresOn` = hôm nay (ICT) bị từ chối; +10 năm đúng ngày được chấp nhận, +1 ngày bị từ chối.
- DOB: thiếu, `2004-02-30`, `1899-12-31`, ngày mai, `dd/MM/yyyy` bị từ chối; `1900-01-01` và hôm nay được chấp nhận.
- MSSV có khoảng trắng, có dấu, 13 ký tự bị từ chối.
- 48 byte vừa đủ; 49 byte bị chặn và hồ sơ **không bị cắt**.
- NFD 80 byte nhưng NFC 48 byte → hợp lệ.
- U+0000 bị từ chối.
- `plusYears(29/02)` → 28/02.

### 5.3 Build & test (chạy thật, 03/12)

| Lệnh | Kết quả |
|---|---|
| `JAVA_HOME=".../jbr" ./gradlew assembleDebug testDebugUnitTest --rerun-tasks` | **EXIT 0 — 174 test, 0 fail, 0 error.** LibraryRules 6, BasicAuthInterceptor 4, RemoteAuth 12, **RemoteCardIssue 19**, RemoteCardPin 20, RemoteCardSession 17, RemoteStudent 15, FmtIso 2, CardPinGate 23, CardSessionLifecycle 18, **IssueCardDraft 17**, **IssueFlow 21** |
| `./gradlew -Psmartlib.remoteAuth=false compileDebugJavaWithJavac` (Chế độ Demo) | EXIT 0 |
| `./gradlew -Psmartlib.remoteCardIssue=false -Psmartlib.remoteCardPin=false compileDebugJavaWithJavac` | EXIT 0 |
| `./gradlew assembleDebug` (mặc định; BuildConfig `REMOTE_CARD_ISSUE=true`) | EXIT 0 |
| Quét `app/src/main` tìm `Log.*`/`System.out`/`printStackTrace` liên quan PIN/PUK/issue, và `HttpLoggingInterceptor` | 0 kết quả. `HttpLoggingInterceptor` chỉ xuất hiện trong chú thích "không gắn". Không có dependency `logging-interceptor` |
| `lintDebug` | Không chạy (RAM) |
| Backend thật / JCIDE / Emulator | **NOT_RUN** (theo yêu cầu lượt này) |

## 6. Git

- Nhánh `feature/m2a-android-card-issuance-prep`, commit local, **không push**.
- Code: `50290a6` — *M2A final: ISSUE_CARD + reconcile via REST M2 v1.0 APPROVED*.
- Tài liệu + Master Spec v1.1: commit kế tiếp (báo cáo này, STATUS, API_INVENTORY, SCREEN_FLOW_MAP, PROJECT_CONTEXT, AGENTS.md, `SMART_LIBRARY_MASTER_SPEC_v1_1.md`).
- Không commit credentials/PIN/PUK. PIN/PUK trong test là giá trị mẫu của contract và giá trị giả lập.

## 7. Blocker còn lại

| # | Nội dung | Ai gỡ |
|---|---|---|
| 1 | **REST E2E chưa chạy:** Backend DEV đang chạy bản trước M2 (B-2), cần restart bản `6ca55a2`; cần được giao reader và **một thẻ BLANK** (thẻ `F102030405060708` đang ACTIVE, không được phát hành lại) | Project Lead / Backend / Applet |
| 2 | **UNKNOWN không xác minh được** (thẻ BLANK, thẻ hỏng/mất) giữ suất của sinh viên vô thời hạn; chưa có API thu hồi/huỷ có audit (OD-06). Android hiển thị và khoá, không tự giải quyết | Project Lead |
| 3 | **Không có API tra cứu operation theo `idempotencyKey`.** Nếu app bị đóng khi chưa biết `operationId`, Android chỉ xác minh được bằng GET_STATUS (thẻ ACTIVE + `studentId` khớp). Trường hợp thẻ BLANK cần thủ thư chủ động bỏ khoá cục bộ (Backend vẫn chặn bằng `STUDENT_ALREADY_HAS_CARD`) | Backend (đề xuất endpoint) / Project Lead |
| 4 | **HTTP cleartext ở dev** (`10.0.2.2`): PIN/PUK đi không mã hoá; production phải dùng HTTPS (B-5/B-6 Backend) | Hạ tầng |
| 5 | **Chưa có API UNBLOCK/gia hạn bằng PUK**, ảnh chip ≤3072 byte, và tra tên/MSSV theo CardID trước PIN | Milestone sau |
| 6 | **Chưa chạy Emulator UI** cho wizard 6 bước (RAM host thấp), nên FLAG_SECURE và bố cục chưa xác minh trên thiết bị | Android / người dùng |
| 7 | **Claim idempotency của Backend nằm trong RAM** → chỉ đúng với một instance (B-8) | Ghi nhận |

## 8. Trạng thái

| Chức năng | IMPLEMENTED | REAL BACKEND INTEGRATED | E2E VERIFIED |
|---|---|---|---|
| ISSUE_CARD `POST /cards/issue` | **Có** (MockWebServer + unit) | Chưa | Chưa |
| Reconcile `POST /cards/operations/{id}/reconcile` | **Có** (MockWebServer + unit) | Chưa | Chưa |
| Idempotency / RETRY_SAME / UNKNOWN / UNVERIFIED | **Có** (unit + MockWebServer) | Chưa | Chưa |
| VERIFY_PIN / GET_INFO (đối chiếu APPROVED) | **Có** (từ `ac16fbe`, không đổi) | Chưa | Chưa |
| Master Spec v1.1 trong repo Android | **Đã đồng bộ** | — | — |

Nhãn trong `ANDROID_IMPLEMENTATION_STATUS.md`: B02, B04, C01 = **IMPLEMENTED — UNVERIFIED REAL BACKEND**. **Không có E2E PASS.**
