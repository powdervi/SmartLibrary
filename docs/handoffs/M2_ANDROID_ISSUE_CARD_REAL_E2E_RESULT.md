# M2B.4 — REAL ANDROID ISSUE_CARD E2E

> **Ngày:** 2026-12-03, 21:10–21:56 (ICT). **Tác giả:** Android Agent. **Nhánh:** `feature/m2a-android-card-issuance-prep`.
> **Kết luận M2B.4: PASS (có ghi chú).** Đã phát hành đúng **một** thẻ thật theo đường Android ADMIN → REST → MySQL → CardGateway → PC/SC → JCIDE LibraryApplet. Sau đó Eject → Insert → VERIFY_PIN → GET_INFO → Eject đều thành công.
> Lượt chạy phát hiện 2 lỗi Android, đều đã sửa (§8). **M2 tổng thể chưa PASS** (§10).
> **Không** Terminate/Run/reset JCIDE, **không** sửa trực tiếp MySQL, **không** thử PIN/PUK sai, **không** phát hành bằng curl.

## 1. Môi trường thực tế

| Mục | Giá trị |
|---|---|
| Backend | **PID 221996**, bản `6ca55a2` (HEAD Backend `2539fed`, chỉ khác tài liệu). Chỉ một tiến trình LISTEN `:8080`. JDBC `jdbc:mysql://localhost:3306/smart_library`. Không khởi động instance khác |
| Tài liệu đã đọc | `REST_API_CONTRACT_M2_APPROVED.md` v1.0, `M2_BACKEND_SINGLE_CARD_DEMO_PLAN.md` (M2B.3). **`M2_APPLET_BLANK_RESET_RESULT.md` không tìm thấy trên máy** (đã tìm trong `IdeaProjects`, `AndroidStudioProjects`, `Desktop`, `Documents`); dùng tóm tắt của Project Lead (GET_STATUS `00030500000000000000009000`) |
| JCIDE | Đang chạy. `GET /virtual-readers`: Reader 0 `cardPresent=true`. Theo log, không có phiên Backend nào mở trước lượt này (opened = closed) |
| Dữ liệu trước test (REST ADMIN, chỉ GET) | `cards` = 0; `issuanceStatus=UNKNOWN/PENDING` = 0; `students?keyword=M2DEMO` = 0 |
| Emulator | AVD `Pixel_4_XL` (Android 13), `emulator-5554`, headless `-memory 1536`. Host RAM trống khoảng 1 GB; một lần SystemUI ANR, xử lý bằng "Close app" |
| APK | Debug, `API_BASE_URL=http://10.0.2.2:8080/`, `REMOTE_AUTH/STUDENTS/CARD_SESSION/CARD_PIN/CARD_ISSUE=true`. Lần ISSUE dùng HEAD `9b4380c`; lần VERIFY sau phát hành dùng bản đã sửa BUG-2 |
| Bí mật | PIN do người kiểm thử đặt: 6 chữ số ngẫu nhiên từ `/dev/urandom`, loại chuỗi lặp/tuần tự. PUK do app sinh bằng SecureRandom. Cả hai lưu trong `C:\Users\Acer\.smartlib-m2demo01-card.env` (**ngoài mọi repo**, biến `CARD_PIN`/`CARD_PUK`). Không in, không log, không commit, không chụp |

**Đối chiếu contract trước khi gửi:**
- `IssueBody` gửi đúng 6 field `{idempotencyKey, sessionId, studentId, pin, puk, expiresOn}`, khớp contract §1.1.
- Backend `ErrorCode.CARD_OPERATION_UNKNOWN` = 502 (BAD_GATEWAY), khớp contract §0.2/§1.4.
- Android `IssueFlow`: 502 `CARD_OPERATION_UNKNOWN` → trạng thái `UNKNOWN`, giữ `operationId`, khoá phát hành lại, chỉ còn reconcile. Lỗi mạng/timeout → `RETRY_SAME`: chỉ gửi lại khi người dùng bấm, cùng key và cùng body.

## 2. Sinh viên demo

| Bước | Kết quả |
|---|---|
| Tạo hồ sơ | **REST `POST /api/v1/students` → 201**, `id=4`, `M2DEMO01`, "Sinh Viên Demo Phát Hành", 2005-03-15, "Demo M2 CNTT". Body gửi từ file UTF-8 (đã kiểm byte `303 252`…) |
| Vì sao không tạo qua UI | Màn Thêm bạn đọc (A02) có tích hợp Backend, nhưng tự động hoá qua `adb shell input text` **không gõ được chữ tiếng Việt có dấu**. Prompt cho phép dùng REST trong trường hợp này |
| Kiểm tra sau tạo | `GET /students/4/cards` → `[]`; `GET /cards?studentId=4` → 0. UI Android hiển thị đúng dấu (danh sách Bạn đọc, hồ sơ, wizard bước 1: "Họ tên 27/48 byte · Lớp/Khoa 12/32 byte") |

## 3. Phát hành: từng bước UI / REST / APDU / MySQL

### 3.1 Lần chuẩn bị thứ nhất: **không gửi ISSUE**

| Giờ | Sự kiện |
|---|---|
| 21:25:33 | Insert → `POST /card-sessions` 201, phiên `4f200b04…`, UI CONNECTED · **BLANK** · CardUID `0000000000000000` |
| 21:26–21:28 | Wizard: BLANK, hạn 03/12/2030, PIN nhập 2 lần khớp, PUK hiển thị → lưu vào fixture → tích "Đã ghi PUK" → Ẩn PUK → bước Xác nhận |
| 21:27:48 | **Backend đóng phiên do idle timeout (2 phút).** Lúc này wizard vẫn hiện nút "Phát hành thẻ" (xem BL-3) |
| 21:28:52 | Script dừng **trước** khi gửi ISSUE vì không mở được hộp thoại xác nhận (lỗi định vị của script, xem §8). **Không có request ISSUE nào** |
| Dọn dẹp | Xoá PUK chưa dùng khỏi fixture. Thoát wizard. Eject phiên đã hết hạn → `DELETE` → 404 `CARD_SESSION_NOT_FOUND` → UI NO CARD (đúng xử lý) |

### 3.2 Lần phát hành thật

Script rút gọn để chạy hết trong khoảng idle 2 phút.

| Giờ | UI Android | REST | APDU (log Backend) | Ghi chú |
|---|---|---|---|---|
| 21:34:23 | Cắm thẻ · Reader 0 | `POST /card-sessions` **201**, phiên `dc414fd8…` | SELECT `A4` 9000; GET_STATUS `04` 9000 | |
| +19 s | Wizard bước 2: CardUID `0000000000000000`, **Applet State BLANK**, Reader 0, hạn 03/12/2030 | — | — | BLANK được xác nhận **ngay trước** ISSUE, trên phiên mới |
| +76 s | PIN đặt 2 lần, khớp. PUK 8 số hiển thị một lần → lưu vào fixture riêng → "Tôi đã ghi PUK lên phiếu niêm phong" → Ẩn PUK | — | — | Trong UI chỉ có chấm tròn cho PIN; PUK bị xoá khỏi màn hình |
| +87 s | Xác nhận: Sinh Viên Demo Phát Hành / M2DEMO01 / Reader 0 / 03/12/2030 / PIN "(ẩn)" / PUK "Thủ thư đã lưu (ẩn)" | — | — | Chốt chặn: đúng sinh viên, đúng phiên BLANK, PUK đã xác nhận, còn dưới 105 s |
| 21:36:01 (+99 s) | "Phát hành thẻ" → hộp thoại → **Phát hành** (bấm **một** lần) | `POST /cards/issue` (một request, một `idempotencyKey`) | 21:36:08 GET_STATUS (kiểm BLANK); 21:36:09 GET_STATUS (trong exclusive unit); **21:36:10.288 `INS=01 Lc=131 sensitive` → SW 9000**; 21:36:10.328 GET_STATUS 9000 | Log: "Card operation 1: card **63919D6BCCF77C08** issued to student 4" |

**HTTP của ISSUE:** UI không ghi lại được mã trả về do lỗi BUG-2 (§8).
- Theo contract §1.3/§1.5, operation mới không replay thì trả **201**.
- Bằng chứng: Backend chỉ nhận **một** request issue (một requestId, một INS 01). Operation `SUCCEEDED` với `createdAt` = lần ghi đầu, không phải replay. App đi vào `renderSuccess`, nhánh chỉ chạy ở trạng thái `SUCCEEDED`.

### 3.3 MySQL sau ISSUE (REST ADMIN, chỉ GET, không dùng client MySQL)

| Kiểm tra | Kết quả |
|---|---|
| `GET /cards?studentId=4` | **1** thẻ: `id=1`, `cardUid=63919D6BCCF77C08`, **`issuanceStatus=ISSUED`**, **`managementStatus=ACTIVE`**, **`current=true`**, `expiresOn=2030-12-03`, `issuedAt=2026-12-03T14:36:10.472Z`, `synced.appletState=1` (ACTIVE), PIN 3, PUK 5 |
| `GET /cards/1/operations` | **1** operation: `id=1`, `ISSUE_CARD`, **`status=SUCCEEDED`**, **`swHex=9000`**, `failureReason=null`, `actorUserId=3` (dev.admin), `startedAt 14:36:09.464Z` ≤ `completedAt 14:36:10.472Z` |
| `cards?issuanceStatus=UNKNOWN` / `PENDING` | 0 / 0 |
| CardID MySQL = Applet | `63919D6BCCF77C08` khớp ở cả ba nơi: log Backend, MySQL `card_uid`, và GET_STATUS chip ở phiên sau (§5). 16 ký tự hex, không phải toàn 0 |

## 4. CardID mới

**`63919D6BCCF77C08`** (`cards.id=1`, sinh viên `id=4` M2DEMO01, hạn 2030-12-03).

## 5. Kiểm tra sau phát hành (APK đã sửa BUG-2)

| Giờ | UI | REST | APDU / log |
|---|---|---|---|
| 21:48:17 | Đăng nhập lại → Đầu đọc → Cắm thẻ | `POST /card-sessions` **201**, phiên `dd04f7bf…` | SELECT 9000, GET_STATUS 9000 |
| 21:48:46 | **CONNECTED · ACTIVE**, CardUID **`63919D6BCCF77C08`** (không đổi), PIN 3, PUK 5, "Thẻ trong hệ thống **#1**", "Sinh viên **#4**" | — | Lần đầu Android thấy liên kết CardID → MySQL |
| 21:48:50–58 | Quét dữ liệu bảo vệ trước PIN trên 2 trang: **không có** | — | Không có INS 30 trước VERIFY |
| 21:49:52 | Nhập PIN fixture → **Xác thực PIN** (bấm một lần) | `verify-pin` **200** | 21:49:54 **`INS=20 Lc=6 sensitive` → SW 9000**; "PIN verified on card 63919D6BCCF77C08" |
| 21:49:55 | Hồ sơ hiển thị | `profile` **200** | **`INS=30 Le=100` → 100 B + 9000** |
| 21:50:34 | **Rút thẻ · đóng phiên** | `DELETE` **204** | "dd04f7bf… closed (closed by client)" |
| 21:50:51–57 | NO CARD, "Đã rút thẻ · phiên đã đóng"; quét dữ liệu bảo vệ: **không còn** | — | — |

**So sánh GET_INFO từ chip với M2DEMO01:**

| Trường | Chip (UI Android) | MySQL / request | |
|---|---|---|---|
| MSSV | `M2DEMO01` | `M2DEMO01` | ✅ |
| Họ và tên | `Sinh Viên Demo Phát Hành` | giống | ✅ (UTF-8 đúng dấu) |
| Ngày sinh | `15/03/2005` | `2005-03-15` | ✅ |
| Lớp / Khoa | `Demo M2 CNTT` | giống | ✅ |
| Hạn thẻ | **chưa ghi lại được.** Dòng "Hạn thẻ" nằm dưới mép màn hình lúc dump UI | `2030-12-03` (MySQL) | ⚠️ Không VERIFY lần hai chỉ để xem dòng này |

- **FLAG_SECURE:** `screencap` = 0 byte khi hồ sơ hiển thị, 199 KB sau Eject.
- **Lượt PIN:** VERIFY đúng ngay lần đầu, không có lần sai nào.

## 6. Bằng chứng log và an toàn bí mật

- **APDU gửi tới thẻ từ 21:14 tới hết lượt:**
  - `A4`×3, `04`×1267, **`01`×1**, **`20`×1**, **`30`×1**;
  - 1264 lần GET_STATUS dư là do vòng lặp BUG-2, đều chỉ đọc.
- **Log:** `WARN`/`ERROR` = 0; `backend-dev.err.log` = 0 byte.
- **Phiên:** cân bằng **8 opened / 8 closed**.
  - Trong lượt này: `4f200b04` (idle), `dc414fd8` (idle, xem BUG-2), `dd04f7bf` (DELETE 204).
  - Không còn phiên nào mở. Emulator đã tắt.
- **Quét PIN/PUK, không in giá trị:**
  - `logs/` Backend: PIN 0, PUK 0;
  - file đã track trong repo Android: 0;
  - scratchpad (UI dump, ảnh, script): 0.
- **Thiết bị:** `shared_prefs/smartlib_pending_issue.xml` rỗng (`<map />`), marker đã được xoá sau SUCCEEDED.
- **Bảo vệ khi script dừng:** mỗi lần dừng đều xoá UI dump chứa PUK trước tiên.

## 7. Kết quả theo yêu cầu

| Yêu cầu | Kết quả |
|---|---|
| ISSUE thành công lần đầu (201) | ✅ (một request, SUCCEEDED, không replay; mã HTTP suy từ contract và journal, §3.2) |
| Đúng một APDU ISSUE_CARD | ✅ INS 01 × 1 |
| Applet SW 9000 | ✅ |
| GET_STATUS → ACTIVE | ✅ (log ngay sau ISSUE; UI phiên sau) |
| CardID 16 hex, khác toàn 0 | ✅ `63919D6BCCF77C08` |
| MySQL `cards`: ISSUED / ACTIVE / `current=true` | ✅ |
| MySQL `card_operations`: SUCCEEDED, `swHex=9000` | ✅ |
| CardID MySQL = Applet | ✅ |
| Eject 204 → Insert: ACTIVE, CardID không đổi | ✅ (phiên phát hành `dc414fd8` đóng do idle chứ không phải DELETE, xem BUG-2; phiên kiểm tra `dd04f7bf` DELETE 204) |
| VERIFY_PIN với PIN mới, một lần | ✅ 200, SW 9000 |
| GET_INFO khớp M2DEMO01 | ✅ 4/5 trường đã đối chiếu; hạn thẻ trên chip chưa ghi lại được (⚠️) |
| Eject xoá dữ liệu bảo vệ, giải phóng reader | ✅ |
| Không lộ PIN/PUK | ✅ |

## 8. Bug phát hiện

| ID | Loại | Mô tả | Xử lý |
|---|---|---|---|
| **BUG-2** | Android, **nghiêm trọng vừa**, đã sửa | Sau khi ISSUE thành công, `RemoteIssueCardFragment.renderSuccess()` gọi `device().refreshStatus()`. Kết quả mới của `remoteSession` kích observer, observer gọi `result()`, `result()` lại gọi `renderSuccess()`, tạo **vòng lặp GET_STATUS vô hạn**: khoảng 2–4 request/giây, 1264 lần INS 04 trong khoảng 7 phút. Chỉ là lệnh đọc nên **không có lệnh ghi**, không ảnh hưởng thẻ hay DB. Hậu quả: UI không bao giờ ở trạng thái idle (uiautomator không dump được); phiên phát hành được giữ sống tới khi app xuống nền, sau đó Backend đóng do idle chứ không phải DELETE | Thêm field `refreshedAfterSuccess`: chỉ một GET_STATUS cho mỗi flow thành công. Build và 174/174 test pass. **Chưa kiểm lại trên Emulator ở màn kết quả phát hành**, vì lượt này chỉ cho phép một lần ISSUE. Khi dừng vòng lặp chỉ dùng HOME, không force-stop |
| **BUG-3** | Android, UI, đã sửa | Banner "CHẾ ĐỘ MÔ PHỎNG · dữ liệu màn hình này chưa lấy từ Backend" hiện trên wizard phát hành Remote, dù màn này dùng Backend thật | `MainActivity`: ẩn banner ở `remoteIssueCard` khi `REMOTE_CARD_ISSUE`. Đã kiểm trên Emulator: wizard không còn banner |
| BL-3 | Backlog UX (chưa sửa) | **Idle 2 phút của Card Session ngắn so với wizard 6 bước.** Lần đầu (tự động hoá chậm) mất hơn 3 phút từ Insert tới Xác nhận và phiên hết hạn. Wizard không biết phiên đã hết hạn (app không polling) nên vẫn bật "Phát hành thẻ". Nếu bấm, Backend trả `CARD_SESSION_NOT_FOUND` **trước** khi ghi journal và không gửi APDU, nên an toàn nhưng gây khó chịu. Người thật (đặt PIN 2 lần, ghi PUK lên phiếu) dễ vượt 2 phút | Đề xuất cho Project Lead: (a) bước Xác nhận đọc lại GET_STATUS, vừa kiểm BLANK vừa làm mới idle; hoặc (b) Backend nới idle cho phiên phát hành. Không tự đổi contract |
| SCRIPT | Kiểm thử (không phải app) | Script khớp nhầm tiêu đề "Phát hành thẻ" thay vì nút bấm. `uiautomator dump` lỗi trả file cũ khi UI không idle | Đã sửa script: chọn node clickable/`wz_primary`; xoá `/sdcard/ui.xml` trước mỗi lần dump |

**Commit code:** xem §9.

## 9. Build / test / Git

| Lệnh | Kết quả |
|---|---|
| `./gradlew assembleDebug` (APK phát hành) | EXIT 0 |
| `./gradlew assembleDebug testDebugUnitTest` (sau BUG-2 và BUG-3) | **EXIT 0 — 174/174 pass** |
| `lintDebug` | Không chạy (RAM) |

Commit local trên `feature/m2a-android-card-issuance-prep`, **không push**: code `445a40b` (BUG-2, BUG-3) và tài liệu (báo cáo này + STATUS). Không commit fixture, ảnh hay UI dump.

## 10. Kết luận

| Hạng mục | Trạng thái |
|---|---|
| **M2B.4 Android ISSUE_CARD E2E thật** | **PASS** (một lần, SUCCEEDED, CardID `63919D6BCCF77C08`, MySQL khớp chip) |
| Sau phát hành: Insert / VERIFY_PIN / GET_INFO / Eject | **PASS**. Hạn thẻ trên chip chưa đối chiếu bằng UI (⚠️) |
| B02 ISSUE_CARD (Remote) | **REAL BACKEND INTEGRATED — E2E VERIFIED** (đường thành công). Đối soát UNKNOWN **chưa** chạy thật (chỉ MockWebServer) |
| BUG-2 fix | IMPLEMENTED; build và test pass; **chưa kiểm trên Emulator** ở màn kết quả |
| **M2 tổng thể** | **Chưa đánh dấu PASS**: reconcile UNKNOWN và replay (RETRY_SAME) chưa kiểm với Backend thật; BUG-2 fix chưa kiểm E2E; BL-3 cần quyết định |
