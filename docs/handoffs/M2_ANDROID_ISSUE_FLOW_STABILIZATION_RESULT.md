# M2B.5 — ANDROID ISSUE FLOW STABILIZATION

> **Ngày:** 2026-12-03, 22:00–22:25 (ICT). **Tác giả:** Android Agent. **Nhánh:** `feature/m2a-android-card-issuance-prep`.
> **Kết luận M2B.5: PASS** ở mức unit test và Mock HTTP test, cộng một smoke test chỉ đọc trên Emulator.
> Các nhánh mới của bước Xác nhận và màn kết quả **chưa** được kiểm E2E với ISSUE thật, vì lượt này không phát hành thêm thẻ (§5).
> **Không** gửi ISSUE_CARD, **không** có APDU ghi, **không** đổi trạng thái thẻ ACTIVE `63919D6BCCF77C08`, không Terminate/Run JCIDE, không sửa MySQL, không thử PIN/PUK.

## 1. BUG-2: vòng lặp GET_STATUS sau ISSUE thành công

**Review nguyên nhân.**
- Observer `device().remoteSession()` trong `RemoteIssueCardFragment` gọi `result()` mỗi khi phiên đổi, nếu wizard đang ở RESULT và flow không bận.
- `renderSuccess()` cũ gọi `device().refreshStatus()` vô điều kiện.
- `CardSessionLifecycle.refresh()` phát `onChanged` hai lần: khi bắt đầu và khi xong. Mỗi lần đó kích lại observer → `result()` → `renderSuccess()` → refresh mới. Vòng lặp vô hạn, khoảng 2–4 request/giây.

**Sửa.**
- Tách logic sang lớp Java thuần `viewmodel/AfterIssueRefresh`: `shouldRefresh(flow)` trả `true` **đúng một lần** cho mỗi flow ở trạng thái SUCCEEDED.
- `renderSuccess()` chỉ gọi `refreshStatus()` khi guard cho phép.
- Thay cho field tạm `refreshedAfterSuccess` của M2B.4.

**Mức kiểm tra.**

| Mức | Test | Kết quả |
|---|---|---|
| Unit | `AfterIssueRefreshTest.guarded_successScreen_triggersExactlyOneRefresh`: lifecycle thật và repo giả trả **đồng bộ**, để tái hiện đúng vòng observer → render → refresh; thêm 20 lần vẽ lại | **1** GET |
| Unit (đối chứng) | `unguarded_successScreen_loops_controlReproducesBug2`: cùng kịch bản với mã cũ | Lặp **> 200** GET (chặn ở 200). Chứng minh test tái hiện được lỗi |
| Unit | `guard_isPerFlow_andOnlyForSucceeded`: null/READY → false; mỗi flow SUCCEEDED đúng một lần | pass |
| Mock HTTP | `IssueConfirmMockHttpTest.success_checksBlankOnce_issuesOnce_resultScreenRefreshesOnce_noLoop`: MockWebServer với `RemoteCardSessionRepository`/`RemoteCardIssueRepository` thật, callback dồn về một hàng đợi kiểu main thread. Response `201 SUCCEEDED` giả lập; xếp sẵn 10 response GET dư để "bắt" vòng lặp nếu còn | Đúng **4** request: `POST /card-sessions`, `GET status`, `POST /cards/issue`, **một** `GET status`. Các response dư không bị tiêu thụ |
| Emulator | **Không** kiểm màn kết quả thành công: muốn tới màn này phải ISSUE thật, mà lượt này cấm | Chưa E2E (§5) |

Môi trường fake và thật được tách rõ: test fake chỉ chạy trên JVM (MockWebServer `localhost`, JSON giả lập). Lượt này không có bản Emulator nào trỏ tới server giả.

## 2. BL-3: idle timeout của Card Session ở bước Xác nhận

Quyết định Project Lead: xử lý phía Android, giữ nguyên idle 2 phút của Backend.

**Thiết kế (`viewmodel/IssueSessionGate`, Java thuần):**

1. **Kiểm tra phiên.**
   - `check()` = đúng **một** `GET /api/v1/card-sessions/{id}/status` qua `CardSessionLifecycle`. Không gửi chồng request, không polling.
   - Request thành công cũng làm mới idle timeout trên Backend.
   - `autoCheck()` tự kiểm khi vào bước Xác nhận, **tối đa một lần cho mỗi sessionId**, nên vẽ lại UI không gây lặp (bài học BUG-2).
2. **Điều kiện cho phép ISSUE** (`allowsIssue()`), phải đủ cả bốn:
   - phiên còn sống (`CONNECTED`);
   - đúng đầu đọc thủ thư đã chọn ở bước 2;
   - GET_STATUS gần nhất **trên chính phiên đó** trả `BLANK`;
   - kết quả kiểm còn mới, dưới `FRESH_MS` = 60 s.
   Quá 60 s thì bấm "Phát hành thẻ" chỉ chạy kiểm tra lại, **không** mở hộp thoại.
3. **Phiên hết hạn** (404 `CARD_SESSION_NOT_FOUND`, 5xx như 504 `CARD_TIMEOUT`):
   - lifecycle bỏ phiên, gate chuyển `EXPIRED`;
   - `prepare(flow)` từ chối, nên **không bao giờ gửi ISSUE trên sessionId cũ**.
4. **Kết nối lại.**
   - Nút "Mở phiên mới" gọi `POST /card-sessions` trên **đúng đầu đọc đã chọn**.
   - Phiên mới được tự kiểm BLANK một lần.
   - Thủ thư **tự** bấm "Phát hành thẻ" rồi xác nhận hộp thoại. **Không tự gửi ISSUE khi vừa kết nối lại.**
5. **Gắn phiên mới cho flow** (`IssueFlow.rebindSession`):
   - chỉ khi flow **READY và chưa gửi lần nào** (`sends == 0`);
   - giữ nguyên `idempotencyKey` (chưa từng dùng) và PUK mà thủ thư đã lưu.
   - Sau lần gửi đầu, body cố định: `RETRY_SAME` gửi lại cùng key và cùng body (kể cả `sessionId` cũ), đúng Contract M2 §1.5 (Backend replay theo key trước khi kiểm phiên). `UNKNOWN` vẫn chỉ đối soát.
   - `sessionId` của `IssueFlow` chuyển thành private, có getter.
6. **Dừng và báo lý do:**
   - đầu đọc bận (`CARD_READER_BUSY` khi mở phiên → `READER_BUSY`);
   - thẻ không BLANK (`NOT_BLANK`, hiện state đọc được);
   - phiên ở đầu đọc khác (`WRONG_READER`, không gửi GET);
   - mất mạng/lỗi tạm (`UNAVAILABLE`: giữ phiên, nút "Kiểm tra lại").
7. **PIN/PUK:** không đổi cách lưu. Chỉ nằm trong RAM của `IssueFlow`; `PendingIssueStore` vẫn chỉ lưu `studentId|key|operationId`.

**Hỗ trợ:**
- `CardSessionLifecycle.refresh(Done cb)`: callback chạy sau khi phiên đã cập nhật và **trước** `onChanged`.
- Phiên bị huỷ giữa chừng thì không gọi callback; gate tự thoát trạng thái CHECKING (`isChecking()` gắn với sessionId).
- `ReaderDeviceViewModel.sessionLifecycle()`.

**UI bước Xác nhận** (`RemoteIssueCardFragment.stepConfirm`), mỗi trạng thái một thông điệp và một nút riêng:

| Trạng thái | Hiển thị | Nút |
|---|---|---|
| CHECKING | "Đang kiểm tra phiên đầu đọc (GET_STATUS)…" | Phát hành (tắt) |
| BLANK_OK | "Phiên hợp lệ · thẻ BLANK (vừa kiểm)…" | **Phát hành thẻ** → hộp thoại; "Kiểm tra lại" |
| EXPIRED | "Phiên đầu đọc đã hết hạn hoặc đã đóng (mã). Không phát hành trên phiên cũ…" | **Mở phiên mới** |
| RECONNECTING | "Đang mở phiên mới trên …" | Phát hành (tắt) |
| READER_BUSY | "Đầu đọc đang bận (CARD_READER_BUSY)…" | Thử mở phiên lại |
| WRONG_READER | "Phiên hiện tại ở đầu đọc X, khác đầu đọc đã chọn…" | Phát hành (tắt); Mở Đầu đọc |
| NOT_BLANK | "Thẻ trong đầu đọc không còn BLANK (state). Dừng phát hành…" | Phát hành (tắt); Kiểm tra lại |
| UNAVAILABLE | "Chưa kiểm tra được phiên (lỗi)…" | Kiểm tra lại |
| UNCHECKED | "Chưa kiểm tra phiên (hoặc kết quả đã cũ)…" | Kiểm tra phiên (+ tự kiểm một lần) |
| Đã gửi ISSUE | Màn kết quả: "Đang phát hành thẻ… Backend ghi ISSUE_CARD · không rút thẻ" (đã có từ M2A) | — |

## 3. Kiểm thử

| Loại | Lớp test | Số test | Nội dung |
|---|---|---|---|
| Unit | `IssueSessionGateTest` | 13 | BLANK với 1 GET; autoCheck một lần dù vẽ lại 50 lần; double-check khi đang chờ; **404 → EXPIRED, chặn ISSUE, flow giữ phiên cũ, không DELETE**; **kết nối lại → kiểm BLANK → rebind giữ key/PUK, `sends=0`**; bận khi mở phiên; bận khi GET rồi kiểm lại; **network/timeout → UNAVAILABLE, giữ phiên**; NOT_BLANK; **kết quả cũ sau 60 s**; sai đầu đọc (0 GET); phiên bị thay giữa lúc kiểm; rebind bị từ chối sau lần gửi đầu (RETRY_SAME) |
| Unit | `AfterIssueRefreshTest` | 3 | §1 |
| Mock HTTP | `IssueConfirmMockHttpTest` | 6 | Thành công không lặp (4 request); **404 → mở phiên mới → BLANK → ISSUE trên phiên mới cùng key** (kiểm body); **504 CARD_TIMEOUT** → bỏ phiên, không ISSUE, kết nối lại; mất mạng khi GET → UNAVAILABLE, không có request ISSUE; thẻ ACTIVE → dừng; bận khi mở phiên |
| Toàn bộ | `./gradlew assembleDebug testDebugUnitTest --rerun-tasks` | **196/196** | EXIT 0 (174 cũ + 22 mới) |
| Lint | `lintDebug` | — | Không chạy (RAM) |

Ghi nhận từ Mock HTTP:
- OkHttp **tự thử lại `GET` ở tầng transport** khi kết nối bị ngắt (`retryOnConnectionFailure` mặc định). Với GET_STATUS chỉ đọc thì vô hại.
- `POST /cards/issue` không bị thử lại ngầm nhờ `IssueBody.isOneShot()`; đã có test trong `RemoteCardIssueRepositoryTest`.

**Emulator, Backend thật, chỉ đọc** (22:17–22:23; AVD `Pixel_4_XL`, APK mới):

| Bước | Kết quả |
|---|---|
| Login ADMIN → Bạn đọc → M2DEMO01 → Phát hành thẻ | Wizard bước 1 hiển thị, **không** có banner mô phỏng |
| Mở Đầu đọc → Insert Reader 0 | `POST /card-sessions` 201 (`f88ac9c8…`); CONNECTED · **ACTIVE** · `63919D6BCCF77C08` |
| Quay lại wizard → bước 2 | "Applet State ACTIVE · Thẻ trong đầu đọc không phải thẻ trắng (BLANK)…"; nút **Tiếp tục `enabled=false`**, không đi tới PIN/PUK/Xác nhận được |
| Đóng phiên | Script tìm sai nút (nhãn "Đầu đọc" trong wizard trùng tên tab), nên phiên **tự đóng do idle** lúc 22:20:49. Sau đó Eject trong app → `DELETE` 404 `CARD_SESSION_NOT_FOUND` → UI NO CARD (đúng xử lý) |
| Log Backend từ 22:00 | APDU: chỉ `A4`×1, `04`×1. **Không** có `01`/`20`/`30`. WARN/ERROR = 0. Phiên: 9 opened / 9 closed |

## 4. Mọi API thật đã gọi trong lượt này (Backend PID 221996)

| API | Số lần | Ghi chú |
|---|---|---|
| `GET /api/v1/auth/me` | 1 | Đăng nhập ADMIN trên Emulator |
| `GET /api/v1/students`, `GET /api/v1/students/4` | vài lần | Danh sách và hồ sơ Bạn đọc |
| `GET /api/v1/virtual-readers` | vài lần | Màn Đầu đọc |
| `POST /api/v1/card-sessions` | 1 | Phiên `f88ac9c8…`, thẻ ACTIVE |
| `DELETE /api/v1/card-sessions/f88ac9c8…` | 1 | 404 (phiên đã hết hạn idle) |
| `POST /api/v1/cards/issue`, `verify-pin`, `profile`, `reconcile` | **0** | Không gọi |

Không có curl/REST thủ công nào trong lượt này. Mọi request khác chỉ tới MockWebServer `localhost` trong unit test.

## 5. Chưa kiểm chứng E2E

| Hạng mục | Lý do / điều kiện |
|---|---|
| Màn "Phát hành thành công" chỉ đọc lại một lần (BUG-2) trên Emulator + Backend thật | Cần một lần ISSUE thật trên thẻ BLANK mới (JCIDE được khởi tạo lại, sinh viên `M2DEMO02`) |
| Bước Xác nhận với phiên thật: BLANK_OK, EXPIRED → "Mở phiên mới" → ISSUE trên phiên mới | Như trên. Đường hết hạn có thể kiểm bằng cách chờ hơn 2 phút ở bước Xác nhận, rồi kết nối lại và phát hành |
| Đối soát UNKNOWN và RETRY_SAME với Backend thật | Chưa có tình huống thật; chỉ có Mock HTTP |
| Hạn thẻ trên chip (GET_INFO) của `63919D6BCCF77C08` | Chưa đối chiếu bằng UI (M2B.4 §5); cần một lần VERIFY_PIN nữa nếu Project Lead muốn |

## 6. Commit

Commit local trên `feature/m2a-android-card-issuance-prep`, **không push**:
- code: `IssueSessionGate`, `AfterIssueRefresh`, `CardSessionLifecycle`, `IssueFlow`, `ReaderDeviceViewModel`, `RemoteIssueCardFragment` và 3 lớp test mới cộng `IssueFlowTestAccess`;
- tài liệu: báo cáo này, `ANDROID_IMPLEMENTATION_STATUS.md`, `ANDROID_SCREEN_FLOW_MAP.md`.

Hash code: `3577166`; tài liệu: commit kế tiếp.

## 7. Kết luận

| Hạng mục | Trạng thái |
|---|---|
| BUG-2 fix | **VERIFIED (unit + Mock HTTP, có test đối chứng tái hiện lỗi)**. Chưa E2E Emulator |
| BL-3 (kiểm phiên ở bước Xác nhận, kết nối lại) | **IMPLEMENTED — unit + Mock HTTP PASS**. Chưa E2E với ISSUE thật |
| Smoke Emulator chỉ đọc (thẻ ACTIVE) | **PASS**: wizard chặn thẻ không BLANK; không có APDU ghi |
| **M2B.5** | **PASS** (trong phạm vi không phát hành thẻ) |
| **M2 tổng thể** | **Không đánh dấu PASS** trong lượt này |
