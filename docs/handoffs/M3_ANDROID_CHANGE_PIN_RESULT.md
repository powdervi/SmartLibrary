# M3-PIN-D1 — ANDROID: CHANGE_PIN QUA BACKEND THẬT — KẾT QUẢ

- Ngày: 04/12/2026 · Nhánh Android: `feature/m3-change-pin` (tách từ `feature/m2c-student-accounts` @ `888c757`, giữ nguyên toàn bộ M2C) · commit local, **chưa push**
- Hợp đồng: Backend `C:\Users\Acer\IdeaProjects\SmartLibrary` nhánh `m3-change-pin` @ `993c3bf` (READ-ONLY), `docs/handoffs/M3_BACKEND_CHANGE_PIN_RESULT.md`
- `M3_APPLET_CHANGE_PIN_READINESS.md`: **không tìm thấy** trên máy (đã tìm trong `C:\Users\Acer`, trừ AppData/.gradle/.m2) → chỉ đối chiếu Applet qua mô tả trong báo cáo Backend §2 (`PinManager.changePin`: 63Cx / 6A80 / 6982 / 6983 / 6985).
- Chỉ CHANGE_PIN. Không làm UNBLOCK_PUK, SET_INFO, PHOTO.

## Kết luận theo mức

| Mức | Trạng thái |
|---|---|
| IMPLEMENTED | ✅ Màn hình, flow, REST client, DTO, xử lý lỗi, bảo mật PIN |
| MOCK TESTED | ✅ **262/262** (`assembleDebug testDebugUnitTest`), +40 test mới (unit + MockWebServer) |
| REAL BACKEND TESTED | ❌ **BLOCKED** — Backend DEV đang chạy chưa có endpoint (xem §6) |
| REAL JCIDE E2E | ❌ Chưa chạy (cố ý: chờ Project Lead) — **không tuyên bố E2E PASS** |

## 1. Màn hình / luồng

**ADMIN → Đầu đọc → chọn đầu đọc → "Cắm thẻ · mở phiên" (thẻ ACTIVE) → "Đổi PIN thẻ"** → `RemoteChangePinFragment` (nav `remoteChangePin`, `access=ADMIN`).

- Nút "Đổi PIN thẻ" (ReaderFragment, khi CONNECTED) chỉ bật khi: thẻ `ACTIVE`, `pinTriesLeft > 0`, có `cardId` (thẻ có trong MySQL), không có request khác trên phiên; nếu khoá thì ghi lý do ngay dưới nút.
- `ChangePinFragment` cũ (wizard Demo, `MockCardRepository`): ở Remote **chuyển hướng ngay** sang `remoteChangePin` → mọi lối vào Đổi PIN ở Remote đều dùng REST thật.
- Màn hình:
  - ghi chú "PIN của THẺ THƯ VIỆN (Java Card)… **không phải mật khẩu đăng nhập ứng dụng**";
  - thẻ đang chọn: CardUID, CardID (`#n`), đầu đọc, số lượt PIN còn lại;
  - 3 ô: PIN hiện tại, PIN mới, Nhập lại PIN mới (số, dạng mật khẩu, tối đa 6);
  - nút **"Xác nhận đổi PIN"** → "Đang kiểm tra…" → "Đang đổi PIN…" (khoá nút, chặn bấm nhiều lần).
- Thành công: **"Đổi PIN thành công"** + CardUID, CardID, trạng thái thẻ (ACTIVE), lượt PIN còn lại; không hiện PIN. Nếu `pinVerified=true` → `CardPinGate.adoptVerified`: về màn Đầu đọc bấm "Đọc lại hồ sơ" (GET_INFO) không cần nhập PIN lại. Eject → Insert → VERIFY_PIN bằng PIN mới dùng luồng M2 có sẵn.
- STUDENT: không có lối vào (Card Session chỉ ADMIN; chưa có ownership contract).

## 2. Tích hợp REST, DTO, logic

| Thành phần | Nội dung |
|---|---|
| `ApiService.changeCardPin` | `POST api/v1/card-sessions/{sessionId}/change-pin` |
| `network/dto/ChangePinBody` | `{"oldPin":"…","newPin":"…"}` dựng thẳng từ `char[]` → byte (không `String`/Gson); chỉ nhận 4–6 chữ số ASCII; `isOneShot()=true` (OkHttp không tự gửi lại); `wipe()` sau phản hồi; `toString()` = `[REDACTED]` |
| `network/dto/ChangePinResponse` → `model/PinChange` | `changed, cardUid, cardId, appletState, pinTriesLeft, pinVerified, changedAt`; `appletState/pinTriesLeft` có thể null (Backend không đọc lại được — PIN vẫn đã đổi); `changed=false` → coi là phản hồi lạ (UNKNOWN) |
| `repository/CardPinChangeRepository` + `RemoteCardPinRepository.changePin` | ghi đè 2 mảng PIN của người gọi ngay khi dựng body; `RepositoryProvider.cardPinChange()` (cờ `smartlib.remoteCardPinChange`, mặc định `true`, cần `remoteCardPin`) |
| `viewmodel/ChangePinFlow` (Java thuần) | gắn với **phiên + thẻ lúc mở** (sessionId, đầu đọc, CardUID, CardID). Xác nhận → kiểm form → **1 `GET /card-sessions/{id}/status`** (cũng làm mới idle 2 phút) → chỉ khi vẫn đúng sessionId + CardUID + CardID + ACTIVE + còn lượt mới gửi **đúng 1 POST**. Không gọi `verify-pin` trước (Backend tự VERIFY). |
| `ChangePinViewModel`, `ReaderDeviceViewModel.newChangePinFlow` | Backend đóng phiên → `life.abandon` (DELETE best-effort) như VERIFY_PIN M2 |
| `RemoteCalls.message` | thêm `CARD_NOT_REGISTERED`, `CARD_NOT_ACTIVE`, `CARD_PIN_CHANGE_UNKNOWN` |
| HTTP timeout | connect 10 s, read/write 20 s (≥ 10 s) |

### Ánh xạ lỗi

| Phản hồi | Trạng thái flow | Hiển thị / hành vi |
|---|---|---|
| Form sai (không phải 4–6 số, mới = cũ, nhập lại khác) | giữ EDITING | lỗi tại ô, **0 request** |
| Phiên đã mất trước khi bấm | SESSION_LOST | "PIN chưa được gửi. Cắm lại thẻ, kiểm tra CardID…", **0 request** |
| GET kiểm phiên: 404/5xx (phiên huỷ) | SESSION_LOST | không gửi POST |
| GET kiểm phiên: mạng/bận | REJECTED | "PIN chưa được gửi — thử lại" (giữ phiên) |
| GET kiểm phiên: CardUID hoặc CardID khác | CARD_CHANGED | dừng, không gửi POST |
| GET kiểm phiên: PIN_BLOCKED / không ACTIVE | BLOCKED / CARD_INVALID | không gửi POST |
| 200 | SUCCEEDED | "Đổi PIN thành công" |
| 400 `VALIDATION_FAILED` | REJECTED | `fieldErrors.oldPin/newPin` tại ô |
| 404 `CARD_SESSION_NOT_FOUND` | SESSION_LOST | cắm lại thẻ; bỏ phiên cục bộ |
| 409 `CARD_MISMATCH` | CARD_CHANGED | "thẻ đã thay đổi", dừng; bỏ phiên |
| 409 `CARD_NOT_REGISTERED` / `CARD_NOT_ACTIVE` / `CARD_NOT_ISSUED` / `CARD_DESTROYED` | CARD_INVALID | thẻ không hợp lệ |
| 409 `CARD_PIN_BLOCKED` | BLOCKED | "cần mở khoá bằng PUK" — **không tự unlock** |
| 422 `CARD_PIN_INCORRECT` | WRONG_PIN (0 lượt → BLOCKED) | "Còn N lần thử" từ `details.pinTriesLeft`; chỉ người dùng gửi lại |
| 409 `CARD_PIN_NOT_VERIFIED`, 502 `CARD_COMMAND_REJECTED`, 409 `CARD_READER_BUSY` | REJECTED | PIN không đổi |
| 409 `CARD_NOT_PRESENT`, 503 `CARD_READER_UNAVAILABLE`, 504 `CARD_TIMEOUT`, 502 `CARD_COMMUNICATION_FAILED` | SESSION_LOST | "mất kết nối đầu đọc/thẻ… PIN chưa đổi, kiểm tra đầu đọc rồi cắm lại"; bỏ phiên |
| 502 `CARD_PIN_CHANGE_UNKNOWN` | UNKNOWN | **"Chưa thể xác định PIN đã đổi hay chưa"**, không thử PIN cũ/mới, không gửi lại; bỏ phiên |
| Mất mạng Android↔Backend / 5xx khác / phản hồi lạ khi POST | UNKNOWN | như trên, không gửi lại |

## 3. Bảo mật PIN

- PIN chỉ ở `char[]`: đọc từ `Editable.getChars`, flow chép bản riêng chỉ trong lúc GET kiểm phiên, giao cho repository (ghi đè khi dựng body) hoặc ghi đè khi huỷ/lỗi; body ghi đè sau phản hồi. Không có getter PIN, không có PIN trong LiveData/`ViewModel` state lâu dài, Bundle, `SavedStateHandle`, SharedPreferences, database.
- Ô PIN: `TYPE_NUMBER_VARIATION_PASSWORD`, `setSaveEnabled(false)`, `IMPORTANT_FOR_AUTOFILL_NO`, tắt long-click (sao chép/dán), xoá khi gửi/kết thúc/rời màn (`onDestroyView`); `ChangePinViewModel.onCleared` → `flow.cancel()` ghi đè PIN đang chờ (đang kiểm phiên thì sẽ không gửi).
- FLAG_SECURE (`SecureScreen`) suốt thời gian màn mở.
- Không retry: `isOneShot()`; flow không có đường gửi lại tự động; 1 POST cho mỗi lần bấm hợp lệ.
- Không log: không có `Log`/`System.out`/`printStackTrace` trong các file Đổi PIN; không thêm logging interceptor.

## 4. Kiểm thử

`JAVA_HOME=".../Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL, 262 test, 0 fail** (trước: 222).

| Suite | Số | Loại |
|---|---|---|
| `ChangePinFlowTest` | 26 | unit (repository giả) |
| `ChangePinBodyTest` | 3 | unit |
| `ChangePinNoLeakTest` | 2 | unit (quét mã nguồn) |
| `ChangePinMockHttpTest` | 9 | MockWebServer + repository REST thật |

Đối chiếu 12 yêu cầu tối thiểu:

| # | Yêu cầu | Test | KQ |
|---|---|---|---|
| 1 | Form hợp lệ → đúng 1 POST | `validForm_checksSessionOnce_thenExactlyOnePost_onSameSession`; Mock: `success_getStatusThenOnePost_exactBody_basicAuth` (GET status + 1 POST, body đúng hợp đồng, Basic Auth) | PASS |
| 2 | PIN không hợp lệ → 0 request | `invalidPins_noRequest` (3/7 số, chữ, rỗng, số full-width, khoảng trắng) | PASS |
| 3 | PIN mới = cũ → 0 request | `newEqualsOld_noRequest` | PASS |
| 4 | Nhập lại không khớp → 0 request | `confirmMismatch_noRequest` | PASS |
| 5 | 200 → thành công | `ok200_succeeded_withCardIdAndActive`; Mock success | PASS |
| 6 | PIN cũ sai → lượt còn lại | `wrongOldPin_showsTriesLeftFromBackend_manualRetryOnly`, `wrongOldPin_lastTry_isBlocked`; Mock `wrongOldPin422_triesLeftFromDetails_noRetry` | PASS |
| 7 | Phiên hết hạn → không gửi CHANGE_PIN | `sessionExpiredAtCheck_404_noChangePin`, `sessionGoneBeforeConfirm_noRequestAtAll`, `reinsertedNewSession_oldFlowNeverSends_newFlowBindsNewSession`, `sessionClosedWhileChecking_sync_abortsWithoutSending`; Mock `sessionExpired404AtCheck_noChangePinSent` | PASS |
| 8 | CardID không khớp → chặn | `differentCardAtCheck_blocked_noPost`, `sameUidButDifferentCardId_blocked_noPost`, `openOnlyForActiveRegisteredCard`; Mock `differentCardAtCheck_noChangePinSent` | PASS |
| 9 | UNKNOWN → không retry | `unknown502_noRetry_sessionAbandoned`, `networkFailureOnPost_isUnknown_noRetry`, `server500_isUnknown_noRetry`; Mock `unknown502_…_neverSecondChangePin` (sau đó chỉ DELETE), `connectionDropAfterPost_isNotRetriedByOkHttp_unknown` (đúng 1 POST) | PASS |
| 10 | Double tap → 1 lần gửi | `doubleTap_sendsOnce`; Mock `doubleTap_onePostOnly` | PASS |
| 11 | PIN không lưu/không log | `callerArraysAlwaysWiped_validOrNot`, `cancelWhileChecking_wipesPin_andNeverSends`, `ChangePinBodyTest.oneShot_wipe_redacted_callerUntouched`, `ChangePinNoLeakTest` (2) | PASS |
| 12 | Remote không gọi MockRepository | Mock `remoteMode_usesRealRestRepository_notMock` (`RepositoryProvider.cardPinChange()` là `RemoteCardPinRepository`); `ChangePinFragment` chuyển hướng ở Remote | PASS |

Thêm: `errorMapping` (11 mã lỗi → trạng thái + bỏ phiên đúng chỗ), `validation400_mapsFieldErrorsToFields`, `networkAtCheck_keepsSession_noPost_manualRetry`, `cardBecameBlockedAtCheck_noPost`, `gateAdoptsVerifiedSession_afterSuccess_noRequest`, `newErrorCodes_haveVietnameseMessages`.

Lint: **không chạy** (từng treo do thiếu RAM).
Emulator: **không chạy** lượt này — Backend chưa có endpoint, và không mở Card Session trên reader khi chưa được bàn giao (P4).

## 5. API thật đã gọi (lượt này)

| Request | Mục đích | Kết quả |
|---|---|---|
| `POST /api/v1/card-sessions/00000000-0000-4000-8000-000000000000/change-pin`, body `{}` (curl, ADMIN) | Thăm dò endpoint: sessionId không tồn tại, **không có PIN**, không thể chạm reader | **404 `RESOURCE_NOT_FOUND`** → bản Backend đang chạy **không có** route change-pin |

Không có request nào khác tới Backend; không mở Card Session, không VERIFY, không CHANGE_PIN, không ISSUE, không chạm JCIDE/MySQL.

## 6. Blockers

1. **Backend DEV chạy bản cũ.** Process 8080 = PID 36976, chạy từ IntelliJ (`target/classes`), khởi động **14:39 04/12**, trước commit `993c3bf` (15:57). `target/classes` đã có `ChangePinRequest.class` (15:47) nhưng process chưa khởi động lại → endpoint trả `RESOURCE_NOT_FOUND`. Theo chỉ thị: **không** tự thay/khởi chạy thêm Backend.
2. `M3_APPLET_CHANGE_PIN_READINESS.md` không có trên máy.
3. Blocker §6.1 trong báo cáo Backend ("thẻ JCIDE `F102030405060708` không có dòng `cards`") đã **cũ**: từ M2B.4 thẻ trong JCIDE là `63919D6BCCF77C08`, MySQL `cards` id 1 ISSUED/ACTIVE (M2DEMO01). Cần Project Lead xác nhận thẻ hiện tại trong JCIDE trước khi chạy.
4. Khôi phục sau `CARD_PIN_CHANGE_UNKNOWN` là thủ công; Backend chưa ghi `card_operations` cho CHANGE_PIN.

## 7. Còn thiếu để chạy E2E trên JCIDE (do Project Lead điều phối)

1. Dừng Backend cũ → chạy **một** Backend build từ `m3-change-pin` @ `993c3bf` (hoặc bản đã merge), `SMARTLIB_PCSC_ENABLED=true`; probe lại: `POST …/{uuid lạ}/change-pin {}` phải trả **400 `VALIDATION_FAILED`** (không còn `RESOURCE_NOT_FOUND`).
2. Xác nhận thẻ trong JCIDE là `63919D6BCCF77C08` (ACTIVE, `cards` id 1) — GET_STATUS đọc được `cardId`.
3. Bàn giao reader (Android Eject, công cụ Applet đóng handle).
4. Người giữ PIN hiện tại (`C:\Users\Acer\.smartlib-m2demo01-card.env`) nhập PIN cũ — không đoán; chuẩn bị PIN mới và lưu ngoài repo **trước** khi bấm.
5. Kịch bản **một lần**: Insert → "Đổi PIN thẻ" → xác nhận → 200 (`pinTriesLeft=3`) → "Đọc lại hồ sơ" (GET_INFO, không nhập PIN) → Eject → Insert → VERIFY_PIN bằng **PIN mới** → Eject. **Không** thử PIN cũ.
6. Nếu `CARD_PIN_CHANGE_UNKNOWN`: dừng, báo Project Lead.
7. Sau chạy: quét logcat/log Backend/scratchpad tìm PIN (0 lần), reader được giải phóng; cập nhật fixture PIN ngoài repo.

## 8. Git

- Nhánh `feature/m3-change-pin` (từ `feature/m2c-student-accounts` @ `888c757`; M2C giữ nguyên). Commit local, chưa push — xem `git log`.
