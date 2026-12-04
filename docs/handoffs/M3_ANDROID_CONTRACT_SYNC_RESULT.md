# M3 FINAL — ANDROID CONTRACT SYNC — KẾT QUẢ

- Ngày: 04/12/2026 · Android: `feature/m3-final` (trước đó code `317c1fa`, docs `a05992a`).
- Contract đối chiếu: Backend `m3-final` @ `4b93eb8`, `docs/contracts/REST_API_CONTRACT_M3.md` (M3 v1.0), đọc trực tiếp, READ ONLY.
- Không gửi lệnh ghi thật. Không chạm JCIDE hay thẻ, không VERIFY, không dùng PUK thật.

## Mismatch đã sửa

| # | Contract | Android trước | Đã sửa |
|---|---|---|---|
| 1 | PATCH profile: request dùng `dateOfBirth` | gửi `birthDate` | `OneShotBody.profile` gửi `dateOfBirth`; `ProfileWriteFlow.F_DOB = "dateOfBirth"` nên lỗi 422 `fieldErrors.dateOfBirth` hiện đúng ô |
| 2 | Profile 200: `{updated, operationId, cardId, verified, mysqlSynced, profile{…}}` | đọc hồ sơ ở mức trên cùng | `CardWriteResponse.profile` (lồng nhau) và thêm `verified`, `mysqlSynced`, `operationId`. UI cảnh báo khi `verified=false` hoặc `mysqlSynced=false` |
| 3 | Photo 200: `{stored, sizeBytes, blocks, sha256, verified, storedAt}` | `photoBytes`, `writtenAt` | đổi sang tên trường của contract |
| 4 | JPEG hợp lệ: bắt đầu `FF D8 FF`, kết thúc `FF D9` | chỉ kiểm `FF D8` | `Jpeg.looksLikeJpeg` kiểm 3 byte đầu |
| 5 | GET photo: gửi `Accept: image/jpeg, application/json`; header `X-Photo-Sha256` | không gửi Accept, không kiểm SHA | thêm `@Headers` Accept; SHA-256 khác header thì không hiển thị (BAD_RESPONSE) |
| 6 | `CARD_WRITE_UNKNOWN` (502) | đã xử lý chung qua `*_UNKNOWN` | thêm thông điệp tiếng Việt riêng |
| 7 | `CARD_WRITE_VERIFY_FAILED` (502, phiên không đóng) | rơi vào nhánh 5xx: UNKNOWN và **bỏ phiên** | xử lý riêng: UNKNOWN, không gửi lại, **giữ phiên** để đọc lại đối soát |
| 8 | SET_PHOTO lỗi ở khối > 0: `details.chipPhoto="NONE"` (thẻ mất ảnh) | báo "ảnh không đổi" | báo "thẻ hiện KHÔNG còn ảnh, cần ghi lại từ đầu" (lỗi thẻ từ chối, chưa verify, transport). Ghi lại chỉ khi người dùng bấm |
| 9 | GET photo 502 `CARD_RESPONSE_INVALID` | bỏ phiên (nhóm 5xx) | FAILED, giữ phiên, cho phép đọc lại |
| 10 | 415 `UNSUPPORTED_MEDIA_TYPE`, 406 `NOT_ACCEPTABLE` | thông điệp chung theo HTTP status | thêm thông điệp riêng |

Đã khớp sẵn, không sửa:
- Path và method của 4 endpoint.
- Envelope `{data}` / `{error}`.
- UNBLOCK `{puk,newPin}`; 422 `CARD_PUK_INCORRECT` + `details.pukTriesLeft`; 409 `CARD_DESTROYED` → thẻ huỷ.
- Sau UNBLOCK `pinVerified=false` → `CardPinGate.afterUnblock` về LOCKED, phải VERIFY bằng PIN mới.
- PUT `Content-Type: image/jpeg` với bytes thô.
- GET trả JPEG binary.
- 400 `VALIDATION_FAILED`/`MALFORMED_REQUEST` → lỗi ô hoặc REJECTED.
- 401 → hết phiên đăng nhập; 403/404/409 theo ánh xạ M2/M3-PIN.
- 5xx/timeout sau lệnh ghi → UNKNOWN, không retry; body one-shot.

## Test

`./gradlew assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL, 317 test, 0 FAIL, 0 SKIP**. Trước là 310, thêm 7:
- VERIFY_FAILED giữ phiên;
- `CARD_WRITE_UNKNOWN` chung;
- `chipPhoto=NONE` ở cả hai trường hợp (thẻ từ chối, mất kết nối);
- `CARD_RESPONSE_INVALID`;
- 415/406 + `CARD_WRITE_UNKNOWN` qua MockWebServer kèm DELETE;
- UNBLOCK → `CARD_DESTROYED`.

Các test MockWebServer đã chuyển sang JSON đúng contract (UNBLOCK/SET_INFO/SET_PHOTO 200, header GET photo, kiểm `Accept`, SHA-256 sai → không hiển thị).

Không có regression M1, M2, M2C, CHANGE_PIN: các suite cũ đều PASS. Lint không chạy.

## Kết luận: Android **READY**, E2E **BLOCKED**

- Android tương thích contract M3 v1.0.
- Backend ở cổng 8080 (PID 43448) vẫn **chưa** chạy bản `m3-final`. Probe bằng sessionId giả, không có PUK/PIN:

  | Request | Kết quả |
  |---|---|
  | `POST /unblock {}` | 404 `RESOURCE_NOT_FOUND` |
  | `PATCH /profile {}` | 405 |
  | `PUT /photo` | 404 `RESOURCE_NOT_FOUND` |
  | `GET /photo` | 404 `RESOURCE_NOT_FOUND` |

- Bỏ chặn khi Project Lead chạy **một** Backend `m3-final` @ `4b93eb8`. Probe lại phải trả `VALIDATION_FAILED`/415/`CARD_SESSION_NOT_FOUND` thay cho `RESOURCE_NOT_FOUND`/405.
- Kịch bản và rủi ro E2E giữ như `M3_ANDROID_FINAL_RESULT.md` §7–8: mỗi lệnh ghi một lần, chỉ dùng PUK đúng, không thử PIN/PUK sai trên thẻ demo.

## Git

Nhánh `feature/m3-final`, commit local (chưa push), xem `git log`.
