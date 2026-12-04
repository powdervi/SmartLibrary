# M3 FINAL — ANDROID: UNBLOCK_PUK / SET_INFO / SET_PHOTO / GET_PHOTO — KẾT QUẢ

- Ngày: 04/12/2026 · Agent: Android · Repo: `BookLibarary2`
- Nhánh: `feature/m3-final`, tách từ `feature/m3-change-pin` @ `f75e3a2`. Giữ nguyên M1, M2, M2C và CHANGE_PIN. Commit local, **chưa push**; xem §6.
- Backend (chỉ đọc): `C:\Users\Acer\IdeaProjects\SmartLibrary`, nhánh `m3-change-pin` @ `c24d1f9`. **Chưa có** `docs/contracts/REST_API_CONTRACT_M3.md` và chưa có code cho 4 endpoint, nên Android code theo endpoint baseline của Master Spec §5.3. **DTO là ĐỀ XUẤT** (§2).
- Không chạm thẻ, JCIDE, MySQL hay reader. Không gửi APDU ghi. Không chạy Backend thứ hai. CHANGE_PIN không viết lại.

## Kết luận theo mức

| Chức năng | IMPLEMENTED | MOCK TESTED | REAL BACKEND TESTED | REAL JCIDE E2E |
|---|---|---|---|---|
| UNBLOCK_PUK (2C) | ✅ | ✅ | ❌ BLOCKED (endpoint chưa có) | ❌ chưa chạy |
| SET_INFO (31) | ✅ | ✅ | ❌ BLOCKED | ❌ |
| SET_PHOTO (33) | ✅ | ✅ | ❌ BLOCKED | ❌ |
| GET_PHOTO (32) | ✅ | ✅ | ❌ BLOCKED | ❌ |
| CHANGE_PIN (đã có) | ✅ không đổi logic | ✅ 40 test vẫn PASS | (người dùng đã demo) | (người dùng đã demo) |

**Không tuyên bố E2E PASS** cho 4 chức năng mới.

## 1. Đã triển khai

### Luồng (ADMIN, màn Đầu đọc, Card Session thật)

| Vị trí trên màn Đầu đọc | Màn hình mới (nav) | Điều kiện bật |
|---|---|---|
| Phiên CONNECTED: "Mở khoá PIN bằng PUK" (thẻ PIN_BLOCKED) hoặc "Quên PIN · đặt lại bằng PUK" (thẻ ACTIVE) | `RemoteUnblockFragment` (`remoteUnblock`) | Có CardID trong MySQL, còn lượt PUK, không request khác |
| Sau VERIFY_PIN: "Sửa hồ sơ trên chip" | `RemoteCardProfileFragment` (`remoteCardProfile`) | Thẻ ACTIVE, phiên đã xác thực PIN |
| Sau VERIFY_PIN: "Ảnh trên chip" | `RemoteCardPhotoFragment` (`remoteCardPhoto`) | Thẻ ACTIVE, phiên đã xác thực PIN |

- Ở chế độ Remote, `PukFragment` và `CardEditFragment` (mode profile/photo) **chuyển hướng ngay** sang các màn trên. Vì vậy Remote không còn đường nào tới `MockCardRepository` hay bước VERIFY_PUK giả lập. Chế độ Demo giữ nguyên.
- STUDENT không có lối vào (Card Session chỉ dành cho ADMIN).

### Khung chung `viewmodel/CardWriteFlow` (cùng quy tắc với CHANGE_PIN)

- Gắn với **đúng phiên và thẻ lúc mở màn**: sessionId, đầu đọc, CardUID, CardID MySQL.
- Bấm xác nhận → **1 `GET /card-sessions/{id}/status`** để kiểm tra đúng phiên, CardUID, CardID và trạng thái thẻ (cùng phiên PIN nếu lệnh cần) → mới gửi **đúng 1 request ghi**. Phiên hết hạn, thẻ khác hoặc mất phiên PIN → **không gửi**.
- Không bao giờ tự gửi lại:
  - body `isOneShot()` nên OkHttp không retry;
  - timeout, mạng, 5xx hoặc mã `*_UNKNOWN` → trạng thái `UNKNOWN`, bỏ phiên cục bộ (DELETE best-effort), yêu cầu cắm lại thẻ và đọc để đối chiếu.
- Chặn bấm nhiều lần: khi đang CHECKING/SENDING, các lần bấm thêm bị bỏ qua.

### UNBLOCK_PUK — `UnblockFlow`

- Nhập PUK (8 số), PIN mới (4–6 số), nhập lại; tất cả gửi trong **một lệnh**. Không cần PIN cũ, không cần phiên PIN.
- Dùng được cho thẻ PIN_BLOCKED và cả thẻ ACTIVE (trường hợp quên PIN).
- Sai PUK: hiện `details.pukTriesLeft` ("Còn N/5 lần thử PUK"), cảnh báo sai hết lượt sẽ huỷ thẻ; chỉ người dùng gửi lại. Hết lượt → `CARD_INVALID` (thẻ đã huỷ).
- Thành công:
  - `CardPinGate.afterUnblock` xoá hồ sơ, về LOCKED, yêu cầu **VERIFY bằng PIN mới**;
  - đọc lại GET_STATUS (lệnh đọc) để cập nhật trạng thái thẻ.

### SET_INFO — `ProfileWriteFlow`

- Sửa họ tên, ngày sinh, lớp/khoa. **MSSV, CardID và hạn thẻ hiển thị chỉ đọc**, không gửi.
- Giá trị điền sẵn là dữ liệu **đọc từ chip (GET_INFO)**; màn hình ghi rõ hồ sơ MySQL được quản lý ở mục Bạn đọc.
- Kiểm tra trước khi gửi:
  - giới hạn đo bằng **byte UTF-8 sau NFC**: tên 48, lớp/khoa 32; quá giới hạn thì báo lỗi, **không tự cắt**;
  - ngày sinh `yyyy-MM-dd` hợp lệ, từ năm 1900 trở đi, không ở tương lai;
  - không có thay đổi → không gửi.
- Thành công → `CardPinGate.rereadAfterWrite` đọc lại GET_INFO, nên màn Đầu đọc hiện đúng dữ liệu trên chip.

### SET_PHOTO / GET_PHOTO — `PhotoWriteFlow`, `PhotoReadFlow`

- Chọn ảnh → `PhotoCompressor` có sẵn: cắt 3×4, nén JPEG lặp tới khi **≤ 3072 B**. Hiển thị số byte và số khối APDU (3072 B → 13 khối).
- Ghi chỉ khi là JPEG hợp lệ (SOI `FFD8` và EOI `FFD9`) từ 1 đến 3072 B.
- Sau khi ghi thành công: tự **đọc lại 1 lần** (GET_PHOTO) và **so khớp từng byte**. Không khớp hoặc không đọc được thì báo, không coi là hoàn tất.
- Mở màn: tự đọc ảnh chip 1 lần (lệnh đọc, cần phiên PIN).
- Khi đọc:
  - ảnh hỏng/cụt hoặc lớn hơn 3072 B → không hiển thị;
  - 404 `CARD_PHOTO_NOT_FOUND` → "Chip chưa có ảnh".
- `CARD_PHOTO_INCOMPLETE` (ghi đứt giữa chừng, có SW rõ ràng) → báo ảnh chip chưa hoàn chỉnh. Ghi lại (từ khối 0) **chỉ khi người dùng bấm**.

## 2. Mapping REST/APDU và DTO đề xuất

Endpoint theo Master Spec §5.3. **Thân/phản hồi là đề xuất của Android** tới khi Backend công bố `REST_API_CONTRACT_M3.md`. Mã nguồn được thu gọn để dễ đổi:
- body: `network/dto/OneShotBody`;
- phản hồi: `network/dto/CardWriteResponse` (đọc lỏng);
- ảnh: `RemoteCardDataRepository.toPhoto`.

| Chức năng | REST | Request (đề xuất) | 200 (đề xuất, mọi trường tuỳ chọn) | APDU |
|---|---|---|---|---|
| UNBLOCK | `POST /api/v1/card-sessions/{id}/unblock` | `{"puk":"<8 số>","newPin":"<4–6 số>"}` | `{cardUid,cardId,appletState,pinTriesLeft,pukTriesLeft,pinVerified,unblockedAt}` | `2C` `[PUK8][len][PIN]` |
| SET_INFO | `PATCH /api/v1/card-sessions/{id}/profile` | `{"fullName","birthDate":"yyyy-MM-dd","classDepartment"}` (NFC; trùng tên trường `CardProfileResponse`) | `{cardUid,cardId,…}`; có thể kèm hồ sơ `{studentCode,fullName,birthDate,classDepartment,expiryDate,updatedAt}` | `31` 84B |
| SET_PHOTO | `PUT /api/v1/card-sessions/{id}/photo` | body nhị phân `Content-Type: image/jpeg`, 1..3072 B | `{cardUid,cardId,photoBytes,blocks,writtenAt}` | `33` × ≤13 khối 240B |
| GET_PHOTO | `GET /api/v1/card-sessions/{id}/photo` | — | `image/jpeg` thô **hoặc** JSON `{"data":{"imageBase64"\|"jpegBase64"\|"photoBase64"\|"base64"}}` | `32` × khối |

Mã lỗi Android xử lý: mã hiện có của M2/M3-PIN, cộng các mã **đề xuất** sau.

| Mã | Hành vi Android |
|---|---|
| 422 `CARD_PUK_INCORRECT` + `details.pukTriesLeft` | WRONG_SECRET, hiện số lượt; 0 → thẻ huỷ |
| `CARD_UNBLOCK_UNKNOWN` / `CARD_PROFILE_UPDATE_UNKNOWN` / `CARD_PHOTO_WRITE_UNKNOWN` (mọi mã `*_UNKNOWN`) | UNKNOWN, bỏ phiên, không gửi lại |
| 422 `CARD_PROFILE_NOT_ENCODABLE` / 400 `VALIDATION_FAILED` + `fieldErrors` | lỗi tại ô, có thể sửa và gửi lại |
| `CARD_PHOTO_INCOMPLETE` | REJECTED, ghi lại chỉ do người dùng |
| `CARD_PHOTO_TOO_LARGE`, `CARD_PHOTO_INVALID` | REJECTED |
| 404 `CARD_PHOTO_NOT_FOUND` (GET) | "Chip chưa có ảnh" |
| 409 `CARD_PIN_NOT_VERIFIED` | NEEDS_PIN, về Đầu đọc xác thực PIN |
| `CARD_PIN_BLOCKED`, `CARD_NOT_REGISTERED`, `CARD_NOT_ACTIVE`, `CARD_DESTROYED`, `CARD_NOT_ISSUED` | BLOCKED / CARD_INVALID |
| 404 `CARD_SESSION_NOT_FOUND`, 409 `CARD_MISMATCH`, `CARD_NOT_PRESENT`, `CARD_READER_UNAVAILABLE`, `CARD_TIMEOUT`, `CARD_COMMUNICATION_FAILED` | SESSION_LOST / CARD_CHANGED, bỏ phiên, cắm lại thẻ |
| Mạng / 5xx / phản hồi lạ sau khi gửi lệnh ghi | UNKNOWN, không gửi lại |

**Đề nghị Backend** khi viết `REST_API_CONTRACT_M3.md`:
1. Xác nhận hoặc đổi tên trường `puk`/`newPin` và `fullName`/`birthDate`/`classDepartment`.
2. Chốt định dạng ảnh (Android đề xuất `image/jpeg` thô cho cả PUT và GET).
3. Trả `pukTriesLeft` trong `details` khi PUK sai.
4. Có mã `*_UNKNOWN` cho lệnh ghi không rõ kết quả.
5. Phân biệt ảnh ghi dở (`CARD_PHOTO_INCOMPLETE` khi có SW, `*_UNKNOWN` khi mất phản hồi).
6. Cho biết UNBLOCK có được phép trên thẻ ACTIVE chưa khoá hay không. Android đang cho phép, theo APDU Contract.

Đổi DTO chỉ cần sửa `OneShotBody`, `CardWriteResponse`, `toPhoto` và test JSON tương ứng.

**Không thay đổi** APDU Contract hay schema MySQL.

## 3. Kiểm thử

Lệnh: `JAVA_HOME=".../Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL, 310 test, 0 FAIL, 0 SKIP**. Trước đó là 262, nên thêm 48.

| Suite mới | Số | Loại |
|---|---|---|
| `viewmodel/CardWriteFlowsTest` | 30 | unit, repo giả |
| `repository/remote/CardDataMockHttpTest` | 11 | MockWebServer + repository REST thật |
| `network/dto/OneShotBodyTest` | 4 | unit |
| `viewmodel/CardWriteNoLeakTest` | 3 | quét mã nguồn |

Nội dung chính đã PASS:
- **UNBLOCK:**
  - hợp lệ → 1 GET kiểm phiên + đúng 1 POST, body/path/Basic Auth đúng;
  - PUK/PIN sai định dạng hoặc nhập lại sai → 0 request;
  - 422 → số lượt PUK lấy từ `details`; hết lượt → thẻ huỷ;
  - UNKNOWN/timeout → không gửi lại, bỏ phiên;
  - mất kết nối sau POST → OkHttp không gửi lại (đúng 1 POST);
  - double tap → 1 lần gửi;
  - phiên hết hạn hoặc thẻ khác → không ghi;
  - huỷ khi đang kiểm → PUK bị ghi đè, không gửi;
  - mảng PUK/PIN bị ghi đè;
  - cổng PIN về LOCKED sau unblock.
- **SET_INFO:**
  - cần phiên PIN;
  - giới hạn byte (tên tiếng Việt 51 B bị chặn, đúng 48 B được nhận);
  - ngày sinh sai/tương lai, không đổi, tên rỗng → 0 request;
  - PATCH UTF-8 đúng;
  - 422 → lỗi tại ô;
  - mất phiên PIN trước khi gửi → không ghi;
  - UNKNOWN → không gửi lại và có DELETE phiên.
- **PHOTO:**
  - số khối 1/238/239/3072 B → 1/1/2/13;
  - 3073 B hoặc không phải JPEG → 0 request, không rời thiết bị;
  - PUT 3072 B đúng `image/jpeg` và đúng byte, rồi GET đọc lại khớp;
  - GET nhận cả JSON base64;
  - ảnh cụt hoặc lớn hơn 3072 B → không hiển thị;
  - 404 → chip chưa có ảnh;
  - INCOMPLETE → chỉ ghi lại khi người dùng bấm;
  - đứt kết nối sau PUT → 1 request, UNKNOWN;
  - cần phiên PIN.
- **Chung:**
  - Remote dùng `RemoteCardDataRepository`, không dùng mock;
  - `PukFragment`/`CardEditFragment` chuyển hướng;
  - không có Log/SharedPreferences/SavedState/file trong mã M3;
  - các ô bí mật tắt lưu trạng thái, autofill, sao chép; bật FLAG_SECURE.
- **Hồi quy:** tất cả test M1/M2/M2C/CHANGE_PIN cũ vẫn PASS.

Không chạy:
- **Lint** (từng treo do thiếu RAM; không kết luận lint pass);
- **Emulator UI** (Backend chưa có endpoint nên không có gì để gọi thật);
- **Real Backend** và **JCIDE**.

## 4. Mock và thật

| Lớp | Trạng thái |
|---|---|
| UI + flow + REST client | Code thật, chạy trên MockWebServer với JSON **đề xuất** |
| Backend thật | **Chưa** — probe bằng sessionId giả (không có PUK/PIN, không thể chạm reader): `POST …/unblock` → 404 `RESOURCE_NOT_FOUND`; `PATCH …/profile` → 405 `METHOD_NOT_ALLOWED`; `PUT …/photo` → 404 `RESOURCE_NOT_FOUND`; `GET …/photo` → 404 |
| JCIDE / thẻ | **Chưa** — không gửi APDU nào |
| Chế độ Demo | `PukFragment`/`CardEditFragment` mock giữ nguyên, có banner |

## 5. Blocker còn lại

1. Backend chưa công bố `REST_API_CONTRACT_M3.md` và chưa có 4 endpoint. Backend DEV ở cổng 8080 vẫn chạy bản không có route này. Theo chỉ thị, Android không thay hay khởi động Backend.
2. DTO là đề xuất. Nếu Backend chốt khác thì phải sửa 3 điểm nêu ở §2 và chạy lại test.
3. Báo cáo Applet (`M3_APPLET_FINAL_RESULT.md`) chưa có, nên hành vi UNBLOCK trên thẻ ACTIVE chưa khoá, SW khi ghi ảnh dở và reset giữa chừng chưa được xác nhận.
4. Lint chưa chạy.

## 6. Git

- Nhánh `feature/m3-final` (từ `feature/m3-change-pin` @ `f75e3a2`, đã gồm M2C và CHANGE_PIN).
- 2 commit local (code+test, docs), chưa push. Working tree sạch sau commit (trừ thư mục build).

## 7. Điều kiện để E2E (do Project Lead tổ chức)

1. Backend build từ nhánh có M3 FINAL, chạy **một** instance trên 8080 với `SMARTLIB_PCSC_ENABLED=true`. Probe lại với sessionId giả: các endpoint phải trả `CARD_SESSION_NOT_FOUND` hoặc `VALIDATION_FAILED`, không còn `RESOURCE_NOT_FOUND`/405.
2. Đối chiếu DTO thật với §2. Nếu khác, Android sửa trước buổi E2E.
3. Applet Agent xác nhận 2C/31/32/33 (ảnh 1/240/241/3072 B, reset giữa upload).
4. Thẻ demo: CardUID `82335DBD1E26390E`, `cards.id=2`, M2DEMO02, ACTIVE. Project Lead bàn giao reader (Android Eject, công cụ khác đóng handle).
5. Người giữ PIN/PUK thẻ demo nhập trực tiếp (không đoán). Chuẩn bị PIN mới và lưu **ngoài repo** trước khi bấm.
6. Kịch bản đề xuất, **mỗi lệnh ghi chạy một lần**:
   1. Insert → VERIFY_PIN → GET_INFO.
   2. "Sửa hồ sơ trên chip" (SET_INFO) → GET_INFO đọc lại khớp; MSSV và hạn thẻ không đổi.
   3. "Ảnh trên chip": đọc ảnh, ghi ảnh nén ≤ 3072 B (SET_PHOTO), đọc lại khớp từng byte (GET_PHOTO).
   4. Eject → Insert → "Quên PIN · đặt lại bằng PUK" với **PUK đúng** (UNBLOCK trên thẻ ACTIVE).
   5. VERIFY_PIN bằng PIN mới → Eject.
7. **Không** thử PUK/PIN sai trên thẻ demo. Các bài khoá PIN hoặc hết lượt PUK chỉ dùng fixture thử nghiệm độc lập (do Applet Agent làm).
8. Sau buổi E2E: quét logcat, log Backend và scratchpad tìm PIN/PUK (phải là 0 lần); cập nhật fixture PIN ngoài repo.

## 8. Rủi ro đối với dữ liệu và thẻ demo

| Rủi ro | Mức | Giảm thiểu |
|---|---|---|
| Nhập sai PUK trên thẻ demo → mất lượt; 5 lần thì thẻ **huỷ vĩnh viễn** | Cao | Màn hình cảnh báo và hiện số lượt; không tự gửi lại; E2E chỉ dùng PUK đúng |
| UNBLOCK đổi PIN thẻ demo → PIN cũ không còn dùng | Trung bình | Chuẩn bị PIN mới trước; cập nhật fixture ngoài repo ngay sau khi chạy |
| SET_INFO ghi đè họ tên/ngày sinh/lớp trên chip, lệch với MySQL | Trung bình | Chỉ ghi khi có thay đổi; đọc lại GET_INFO; đồng bộ/đối soát MySQL là trách nhiệm Backend |
| Ghi ảnh đứt giữa chừng → ảnh chip không hợp lệ | Thấp–TB | Đọc lại và so khớp; INCOMPLETE/UNKNOWN báo rõ; ghi lại từ khối 0 chỉ khi người dùng bấm |
| Kết quả UNKNOWN (UNBLOCK/SET_INFO/PHOTO) | Trung bình | Không retry; bỏ phiên; cắm lại thẻ và đọc GET_STATUS/GET_INFO/GET_PHOTO để đối chiếu |
| DTO đề xuất lệch hợp đồng Backend → lỗi 400 khi E2E | Trung bình | Lỗi 400 không ghi lên thẻ; sửa 3 điểm ở §2 |
| Lộ PIN/PUK | Thấp | `char[]` + ghi đè, body one-shot + wipe, FLAG_SECURE, không lưu trạng thái/autofill/log; test quét mã nguồn |
