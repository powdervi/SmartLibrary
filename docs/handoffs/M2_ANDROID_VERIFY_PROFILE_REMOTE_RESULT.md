# M2A — ANDROID: VERIFY PIN / PROFILE REST INTEGRATION

> **Ngày:** 2026-12-03. **Tác giả:** Android Agent. **Nhánh:** `feature/m2a-android-card-issuance-prep`.
> **Kết luận:** `POST /card-sessions/{id}/verify-pin` và `GET /card-sessions/{id}/profile` đã tích hợp theo **REST M2 DRAFT**, đối chiếu source Backend **`9c5f591`**. Có **MockWebServer test** (20) và unit test vòng đời (23 + 1). Nhãn: **IMPLEMENTED — UNVERIFIED REAL BACKEND**.
> **Chưa** chạy Backend thật/JCIDE/Emulator ở lượt này. **Không** có E2E PASS. **Không** gửi APDU ghi. **Không** sửa Backend hay contract.
> `POST /cards/issue` và reconcile **chưa tích hợp** (D2/D3/D5/D10 chưa được Project Lead duyệt).

## 1. Nguồn đối chiếu (READ-ONLY)

| Nguồn | Nội dung dùng |
|---|---|
| `SmartLibrary/docs/contracts/REST_API_CONTRACT_M2_DRAFT.md` (17:22) | §0.1 `error.details`, §0.2 ErrorCode, §3 verify-pin, §4 profile, §5 luồng, §7 quyền |
| Backend `git show 9c5f591:` (HEAD hiện tại `79464f9` chỉ thêm tài liệu, `src` không đổi) | `CardSessionController` (path, 200), `VerifyPinRequest(@NotNull @SecretDigits(4..6) char[] pin)`, `VerifyPinResponse(verified, cardUid, appletState, pinTriesLeft, verifiedAt)`, `CardProfileResponse(cardUid, studentCode, fullName, LocalDate birthDate, classDepartment, LocalDate expiryDate, source, readAt)`, `ApiError(…, Map details)` `@JsonInclude(NON_EMPTY)`, `ErrorCode` (HTTP của từng mã), `CardSessionService.verifyPin/profile/onBoundCard`, `CardErrors.translateRead` |

Điểm hành vi Backend ảnh hưởng tới Android (đọc từ source):
- Sai PIN → **422** `CARD_PIN_INCORRECT`, `details.pinTriesLeft = x`; khi x = 0 vẫn có thể là `CARD_PIN_INCORRECT` → Android coi là khoá.
- `CARD_PIN_BLOCKED` (409, `pinTriesLeft:0`), `CARD_NOT_ISSUED`, `CARD_DESTROYED` (409): **không** đóng phiên.
- `CARD_MISMATCH` (409): Backend **đóng phiên**. Lỗi transport (502/504/503): phiên bị huỷ.
- `CARD_COMMAND_REJECTED` / `CARD_RESPONSE_INVALID` (502): Backend **không** đóng phiên → Android DELETE best-effort để không giữ reader.
- `profile` trước VERIFY → 409 `CARD_PIN_NOT_VERIFIED`, không gửi APDU; chip `6982` → cùng mã, Backend xoá cờ.
- Lỗi PIN không dùng 401/403 → không lẫn với HTTP Basic.

## 2. Code đã sửa / thêm

| File | Thay đổi |
|---|---|
| `network/ApiService` | `verifyCardPin(sessionId, RequestBody)` → `ApiEnvelope<VerifyPinResponse>`; `cardProfile(sessionId)` → `ApiEnvelope<CardProfileResponse>` |
| `network/dto/VerifyPinResponse`, `CardProfileResponse` (mới) | Khớp record Backend; ngày `yyyy-MM-dd`, `birthDate` nullable; `CardProfileResponse.toString()` che dữ liệu |
| `network/dto/PinBody` (mới) | Body `{"pin":"…"}` dựng từ `char[]` (không qua `String`/Gson), `wipe()` sau khi request xong, **`isOneShot()=true`** để OkHttp không gửi lại ngầm (retryOnConnectionFailure) |
| `network/ApiEnvelope.ApiError` | Thêm `Map<String,Object> details` |
| `model/Result` | Thêm `details` (không null) + `httpFail(…, triesLeft, details)` |
| `repository/remote/RemoteCalls` | `parseError` đọc `details`, `triesLeft = details.pinTriesLeft` (`intDetail`, Gson Double → int); thông điệp tiếng Việt cho `CARD_NOT_ISSUED`, `CARD_PIN_INCORRECT`, `CARD_PIN_BLOCKED`, `CARD_DESTROYED`, `CARD_PIN_NOT_VERIFIED` |
| `repository/CardPinRepository` | `verifyPin` trả `PinVerification` |
| `repository/remote/RemoteCardPinRepository` (mới) | Gọi 2 endpoint qua `RemoteCalls` (401 → hết phiên đăng nhập như M1); xoá `char[]` PIN ngay, xoá body khi xong; PIN không phải chữ số → lỗi cục bộ, không gửi |
| `model/PinVerification` (mới), `model/ProtectedProfile` | Thêm `cardUid`, `readAt`; ngày nullable |
| `repository/RepositoryProvider.cardPin()` | Trả `RemoteCardPinRepository` khi `ApiConfig.REMOTE_CARD_PIN`; `cardIssue()` **vẫn null** |
| `app/build.gradle.kts`, `network/ApiConfig` | Cờ mới **`smartlib.remoteCardPin`** (mặc định `true`) → `BuildConfig.REMOTE_CARD_PIN`; `REMOTE_CARD_PIN = REMOTE_CARD_SESSION && flag` |
| `viewmodel/CardPinGate` | Viết lại theo mã Backend: pha mới `NOT_ISSUED`, `DESTROYED`. 422 → cập nhật lượt thử, **không retry**, 0 lượt → BLOCKED. 409 BLOCKED/NOT_ISSUED/DESTROYED. Lỗi phiên (404, MISMATCH, 403, 5xx) → `onSessionInvalid`. Lỗi mạng khi VERIFY → báo "chưa rõ PIN đã tới thẻ chưa, đọc lại trạng thái", không gửi lại. Profile 409 `CARD_PIN_NOT_VERIFIED` → LOCKED (nhập PIN lại). Profile lỗi mạng → VERIFIED (đọc lại hồ sơ, không VERIFY lại). Đổi phiên/Eject → xoá hồ sơ, bỏ callback trễ. Trạng thái từ GET_STATUS: BLANK → NOT_ISSUED, DESTROYED, PIN_BLOCKED/0 lượt → BLOCKED |
| `viewmodel/CardSessionLifecycle.abandon(Result)` (mới) | FAILED với lỗi đó + DELETE best-effort (404 bỏ qua) — thay `dropLocal` khi cổng PIN báo phiên hỏng |
| `viewmodel/ReaderDeviceViewModel` | `onSessionInvalid` → `life.abandon(r)`; hồ sơ bị xoá qua `syncRemote` → `pinGate.bind(null)` khi rời CONNECTED |
| `ui/admin/card/ReaderFragment` | Khối dữ liệu bảo vệ: thêm NOT_ISSUED ("thẻ trắng chưa có PIN") và DESTROYED. Bàn phím: "Sinh viên tự nhập PIN · Thủ thư không hỏi, không ghi lại PIN". Hồ sơ: `birthDate=null` → "Không có trên thẻ", ngày định dạng `dd/MM/yyyy`, "Đọc lúc". PIN khoá → "cần thủ thư mở khoá bằng PUK". FLAG_SECURE khi hồ sơ hiện (giữ từ M2A) |
| `ui/components/PukOnce` | Chỉ đổi lời cảnh báo theo vai trò mới: **PUK do thủ thư quản lý**, không giao cho sinh viên. **Luồng phát hành không đổi** |

Không đổi: HTTP Basic (`CredentialStore`/`BasicAuthInterceptor`), vòng đời Card Session M1 (POST/GET/DELETE), luồng phát hành (`RemoteIssueCardFragment` vẫn khoá nút). Android không gửi APDU.

## 3. HTTP cases đã kiểm (MockWebServer — `RemoteCardPinRepositoryTest`, 20 test)

| # | Request | Phản hồi giả lập (JSON theo contract/source) | Kỳ vọng Android | KQ |
|---|---|---|---|---|
| 1 | POST verify-pin | 200 `{verified:true, cardUid, appletState:ACTIVE, pinTriesLeft:3, verifiedAt}` | Parse đủ; path `/api/v1/card-sessions/{id}/verify-pin`; `Authorization: Basic`; `Content-Type: application/json`; body đúng `{"pin":"1234"}` | PASS |
| 2 | POST verify-pin | 200 | Mảng PIN của người gọi bị xoá; body `{"pin":"123456"}` | PASS |
| 3 | POST verify-pin | 422 `CARD_PIN_INCORRECT` `details:{pinTriesLeft:2}` | `code`, 422, `triesLeft=2`, `details`, "PIN không đúng.", **không** hết phiên đăng nhập, 1 request | PASS |
| 4 | POST verify-pin | 422 `CARD_PIN_INCORRECT` `pinTriesLeft:0` | `triesLeft=0` | PASS |
| 5 | POST verify-pin | 409 `CARD_PIN_BLOCKED` `pinTriesLeft:0` | code, 409, 0 | PASS |
| 6 | POST verify-pin | 409 `CARD_NOT_ISSUED`; 409 `CARD_DESTROYED` (không details) | code; `triesLeft=-1`; `details` rỗng | PASS |
| 7 | POST verify-pin | 404 `CARD_SESSION_NOT_FOUND`; 409 `CARD_MISMATCH` | code, không hết phiên đăng nhập | PASS |
| 8 | POST verify-pin | 400 `VALIDATION_FAILED` + `fieldErrors[pin]` | `fieldErrors.pin`; thông điệp không chứa PIN | PASS |
| 9 | POST verify-pin | 403 `ACCESS_DENIED` (STUDENT) | 403, **không** hết phiên đăng nhập | PASS |
| 10 | POST verify-pin | 401 `AUTHENTICATION_REQUIRED` | Hết phiên đăng nhập (callback) | PASS |
| 11 | POST verify-pin | 502 `CARD_COMMUNICATION_FAILED` | code, 502 | PASS |
| 12 | POST verify-pin | — (PIN `12a4`) | Lỗi cục bộ `INVALID`, **0 request** | PASS |
| 13 | POST verify-pin | 200 `verified:false` | `BAD_RESPONSE` | PASS |
| 14 | POST verify-pin | Ngắt kết nối sau khi nhận request (server xếp sẵn 200 cho request thứ 2) | `NETWORK`, **đúng 1 request** (không retry ngầm) | PASS |
| 15 | GET profile | 200, `birthDate:null` | Parse đủ, `birthDate=null`; path/method/Basic; `toString` che dữ liệu | PASS |
| 16 | GET profile | 409 `CARD_PIN_NOT_VERIFIED` | code, 409, không có data | PASS |
| 17 | GET profile | 502 `CARD_RESPONSE_INVALID`; 404 `CARD_SESSION_NOT_FOUND` | code | PASS |
| 18 | GET profile | 403 `ACCESS_DENIED` | 403, không hết phiên đăng nhập | PASS |
| 19 | GET profile | 200 thiếu `studentCode` | `BAD_RESPONSE` | PASS |
| 20 | — | `intDetail` (null / chuỗi / Double) | -1 / -1 / 2 | PASS |

Ma trận quyền (contract §7): ADMIN chủ phiên → 200 (case 1, 15); ADMIN khác → 404 `CARD_SESSION_NOT_FOUND` (case 7, 17); STUDENT → 403 (case 9, 18); thiếu/sai Basic → 401 (case 10).

### 3.1 Vòng đời (unit test, repository giả)

`CardPinGateTest` (23): trước VERIFY không có hồ sơ; 200 → GET_INFO → UNLOCKED; `birthDate` null; xoá mảng PIN; PIN sai định dạng không gửi; 422 cập nhật lượt và không retry (lần 2 chỉ khi người dùng nhập lại); 422 x=0 → BLOCKED; 409 BLOCKED (phiên còn); trạng thái BLOCKED/BLANK/DESTROYED từ GET_STATUS → không có bàn phím PIN; 409 NOT_ISSUED/DESTROYED; 404/MISMATCH/502 → phiên hỏng; 400/`CARD_READER_BUSY` → giữ phiên; lỗi mạng → không retry, yêu cầu đọc lại trạng thái; profile 409 NOT_VERIFIED → LOCKED; profile 502 → phiên hỏng; profile lỗi mạng → đọc lại không VERIFY lại; chặn VERIFY đồng thời; **Eject/đổi phiên xoá hồ sơ** và bỏ callback trễ; Đọc lại trạng thái cùng phiên giữ UNLOCKED; không có repo → UNAVAILABLE.
`CardSessionLifecycleTest` +1: `abandon` → FAILED + DELETE, 404 khi DELETE bị bỏ qua.

## 4. Build & test (chạy thật, 03/12 tối)

| Lệnh | Kết quả |
|---|---|
| `JAVA_HOME=".../jbr" ./gradlew assembleDebug testDebugUnitTest --rerun-tasks` | **EXIT 0** — **126 test, 0 fail, 0 error**: LibraryRules 6, BasicAuthInterceptor 4, RemoteAuth 12, **RemoteCardPin 20**, RemoteCardSession 17, RemoteStudent 15, FmtIso 2, **CardPinGate 23**, **CardSessionLifecycle 18**, IssueCardDraft 9 |
| `./gradlew -Psmartlib.remoteAuth=false compileDebugJavaWithJavac` (Demo) | EXIT 0 |
| `./gradlew -Psmartlib.remoteCardPin=false compileDebugJavaWithJavac` | EXIT 0 |
| `./gradlew assembleDebug` (mặc định, `REMOTE_CARD_PIN=true`) | EXIT 0 |
| `lintDebug` | Không chạy (RAM) |
| Backend thật / JCIDE / Emulator | **NOT_RUN** (theo yêu cầu lượt này) |

Lần chạy đầu tiên gặp lỗi biên dịch (chuỗi `\n` bị tách dòng trong `ReaderFragment`), đã sửa rồi chạy lại toàn bộ; số liệu trên là của lần chạy sau khi sửa.

## 5. Tài liệu UI: vai trò PIN / PUK

- **PIN dành cho sinh viên:** sinh viên tự nhập trên bàn phím; thủ thư không hỏi, không ghi lại. PIN chỉ đi qua `PinBody` tới Backend, không log/lưu.
- **PUK thuộc quyền quản lý của thủ thư:** dùng để mở khoá khi sinh viên nhập sai PIN 3 lần (API UNBLOCK chưa có). Lời cảnh báo trong `PukOnce` đã đổi. **Luồng phát hành chưa đổi** cho tới khi D2/D3 được duyệt.

## 6. Nhãn trạng thái

| Chức năng | Nhãn |
|---|---|
| VERIFY_PIN (Reader Remote) | **IMPLEMENTED — UNVERIFIED REAL BACKEND** (MockWebServer + unit) |
| Đọc hồ sơ bảo vệ GET_INFO | **IMPLEMENTED — UNVERIFIED REAL BACKEND** |
| `error.details` / `pinTriesLeft` | IMPLEMENTED (MockWebServer) |
| Phát hành thẻ `POST /cards/issue`, reconcile | **BLOCKED** — chờ duyệt D2/D3/D5/D10 |

## 7. Blockers / việc tiếp theo

| # | Việc | Chủ |
|---|---|---|
| 1 | Contract M2 còn **DRAFT**: `error.details`, mã lỗi PIN 409/422 (M2-D9, D13) chưa được duyệt. Nếu đổi, cập nhật `RemoteCalls`/`CardPinGate` | Project Lead / Backend |
| 2 | Kiểm Real Backend + JCIDE cần **thẻ ACTIVE** (đã phát hành); thẻ test hiện BLANK → VERIFY trả 409 `CARD_NOT_ISSUED`. Có thể kiểm ngay case thẻ BLANK (an toàn, không trừ lượt) khi được dùng reader | Project Lead / Applet Agent |
| 3 | Sai PIN trên thẻ thật **trừ lượt thử**, 3 lần → PIN_BLOCKED, chưa có API UNBLOCK → không thử sai PIN trên thẻ thật cho tới khi có UNBLOCK | Project Lead |
| 4 | Phát hành thẻ / reconcile: chờ duyệt D2, D3, D5, D10 | Project Lead |
| 5 | Emulator chưa xác minh E2E-02/03 và khối PIN mới (RAM host thấp) | Android / người dùng |
| 6 | STUDENT tự đọc thẻ của mình qua Card Session chưa hỗ trợ (M2-D12) | Project Lead |

## 8. Git

- Nhánh `feature/m2a-android-card-issuance-prep` (local, **không push**).
- Code: `ac16fbe` — *M2A: VERIFY_PIN + GET_INFO via REST M2 draft (card-session verify-pin/profile)*.
- Tài liệu: commit kế tiếp (báo cáo này, STATUS, API_INVENTORY, PROJECT_CONTEXT, AGENTS.md).
- Không commit credentials/PIN/PUK. PIN trong test chỉ là giá trị giả lập MockWebServer.
