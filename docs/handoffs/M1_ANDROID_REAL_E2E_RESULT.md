# M1 — ANDROID REAL E2E RESULT

> **CẬP NHẬT 15:54–15:59 (retest sau Backend P0 fix `ab5b207`):** E2E-01 **ĐÃ SỬA** — GET_STATUS đọc lại 3/3 lần PASS trong một phiên (khoảng nghỉ 34/59/91 s), Insert/Eject/Insert lại PASS, không leak phiên. **M1 Android: PASS.** Chi tiết: [`M1_ANDROID_FINAL_RETEST.md`](M1_ANDROID_FINAL_RETEST.md). Nội dung bên dưới giữ nguyên làm lịch sử lượt 11:40–14:27.

> **Ngày:** 2026-12-03 (11:40–14:27, +07). **Tác giả:** Android Agent.
> **Kết luận:** Auth + Sinh viên: **REAL BACKEND INTEGRATED (PASS)**. Card Session: Insert/GET_STATUS ban đầu/Eject **PASS**, đọc lại trạng thái trong cùng phiên **FAIL** (lỗi phía Backend/JCIDE: `CardException` ở APDU GET_STATUS lần 2). **M1 = READY có điều kiện** (xem §9).
> Tài liệu **không** chứa mật khẩu, PIN, PUK hay `Authorization` header. `requestId` đã che. Không dùng kết quả MockWebServer làm bằng chứng E2E.

## 1. Môi trường

| Mục | Giá trị |
|---|---|
| Android repo | nhánh `feature/m1-android-backend-integration`, HEAD **`a660e71`** (trước commit tài liệu này). Commit M1: `045472a` (Card Session code), `a660e71` (docs M1). Chưa push |
| Backend | Git `bf094e5`, **một** instance PID 200144 trên `0.0.0.0:8080` (Backend Agent khởi động; Android **không** tự khởi động thêm), `SMARTLIB_PCSC_ENABLED=true`, MySQL DEV `smart_library`. Theo `M1_BACKEND_RUNTIME_HANDOFF.md` (11:37) |
| Tài khoản | ADMIN `dev.admin` (user 3), STUDENT `sv.dev0001` (user 4, student 2), dữ liệu hư cấu. Mật khẩu đọc từ `C:\Users\Acer\.smartlib-e2e.env` (ngoài repo) bằng script, không in/không log |
| Emulator | AVD `Pixel_4_XL`, Android 13, `emulator-5554`, khởi động lạnh headless (`-memory 1536 -no-window`). APK debug `com.smartlibrary.app` đã cài (`REMOTE_AUTH/STUDENTS/CARD_SESSION=true`). Base URL `http://10.0.2.2:8080/` |
| Reader | `JAVACOS Virtual Contact Reader 0` (JCIDE), có thẻ. Quyền dùng reader: **người dùng (Project Lead) xác nhận cho phép** lúc ~14:20 |
| Điều khiển UI | `adb shell input` + `uiautomator dump` (script trong scratchpad, không phải instrumented test) |

## 2. Build & test (chạy thật)

| Lệnh | Kết quả |
|---|---|
| `JAVA_HOME=".../jbr" ./gradlew assembleDebug testDebugUnitTest --rerun-tasks` (11:08) | **EXIT 0**, unit test **73/73 PASS** (LibraryRules 6, RemoteAuth 12, RemoteStudent 15, RemoteCardSession 17, CardSessionLifecycle 17, BasicAuthInterceptor 4, Fmt 2) |
| `lintDebug` | **Không chạy** (RAM máy ~300–500 MB trống) — không kết luận lint |
| Instrumented/Espresso | Không có |

Lượt E2E này **không sửa code** → không cần build lại.

## 3. PHẦN A — Auth / Sinh viên trên Emulator (Backend thật)

| # | Màn hình / thao tác | Request (suy từ code + xác nhận phía server) | Kết quả trên Emulator | Ảnh |
|---|---|---|---|---|
| A0 | Đăng nhập sai (user không tồn tại) | `GET /auth/me` → 401 `INVALID_CREDENTIALS` | "Tên đăng nhập hoặc mật khẩu không đúng." dưới ô mật khẩu | `redacted/02_wrong_password.png` |
| A1 | Đăng nhập **ADMIN** | `GET /auth/me` → 200 `role:ADMIN` | Vào **Tổng quan thủ thư**, "Chào buổi trưa, cô dev.admin" | `A1_admin_home.png` |
| A2 | Bạn đọc (danh sách) | `GET /students?page=0&size=…` → 200 | "Hiển thị 1 / 1" — `DEV0001 · CNTT-DEMO · Có tài khoản` (đúng DB) | `A2_patron_list.png` |
| A3 | Thêm bạn đọc (MSSV gõ chữ thường `e2e1203a`) | `POST /students` → 201 | Quay về danh sách 2/2; MSSV hiển thị **`E2E1203A`** (server viết hoa) | `A3_after_create.png` |
| A4 | Chi tiết bạn đọc mới | `GET /students/3` → 200 | MSSV, họ tên, ngày sinh 15/08/2004, Lớp `CNTT-E2E`, "Chưa liên kết", Cập nhật 11:48 | `A4_detail.png` |
| A5 | Sửa → Lớp/Khoa `CNTT-E2E-2` | `PATCH /students/3` → 200 | Chi tiết cập nhật `CNTT-E2E-2`, Cập nhật 11:50; ô MSSV khoá ("MSSV không thể thay đổi") | `A5_after_patch.png` |
| A6 | Tìm `DEV` | `GET /students?keyword=DEV` → 200 | 1/1 `DEV0001`. Thêm chip "Chưa có tài khoản" → "Không tìm thấy bạn đọc" (đúng: DEV0001 có tài khoản) | `A6_search_dev.png` |
| A7 | Thêm trùng MSSV `E2E1203A` | `POST /students` → 409 `STUDENT_CODE_ALREADY_EXISTS` | Lỗi "MSSV đã tồn tại" ngay dưới ô MSSV; không tạo bản ghi | `A7_duplicate_409.png` |
| A8 | Đăng xuất ADMIN (Thêm → Đăng xuất) | — | Về màn Đăng nhập, ô trống (không điền sẵn) | — |
| B1 | Đăng nhập **STUDENT** | `GET /auth/me` → 200 `role:STUDENT, studentId:2` | Vào **Trang chủ sinh viên** (không có tab thủ thư), "Xin chào, Sinh Vien Thu Nghiem" | `B1_student_home.png` |
| B2 | Tab Hồ sơ | `GET /students/me` → 200 | MSSV `DEV0001`, họ tên, ngày sinh 06/05/2004, `CNTT-DEMO`, tên đăng nhập `sv.dev0001` | `B2_student_profile.png` |
| B3 | Đăng xuất STUDENT (hộp thoại xác nhận) | — | Về màn Đăng nhập | — |

**Điều hướng theo role: PASS** (ADMIN → `adminHome`, STUDENT → `studentHome`; role lấy từ Backend).

### 3.1 Đối chiếu HTTP trực tiếp (curl từ host, cùng Backend, sau thao tác Emulator)

Credentials đọc từ file `.env`; `requestId`, `createdAt`, `updatedAt` đã che.

```
ADMIN   GET /auth/me → 200 {"data":{"id":3,"username":"dev.admin","role":"ADMIN","status":"ACTIVE","studentId":null}}
STUDENT GET /auth/me → 200 {"data":{"id":4,"username":"sv.dev0001","role":"STUDENT","status":"ACTIVE","studentId":2}}
STUDENT GET /students/me → 200 {"data":{"id":2,"studentCode":"DEV0001","fullName":"Sinh Vien Thu Nghiem","dateOfBirth":"2004-05-06","classDepartment":"CNTT-DEMO","avatarUrl":null,"userId":4,...}}
ADMIN   GET /students?keyword=E2E → 200 {"data":[{"id":3,"studentCode":"E2E1203A","fullName":"E2E Android Test","dateOfBirth":"2004-08-15","classDepartment":"CNTT-E2E-2","avatarUrl":null,"userId":null,...}],"page":{"number":0,"size":10,"totalElements":1,"totalPages":1}}
ADMIN   GET /students?keyword=DEV&hasAccount=false → 200 {"data":[],"page":{"number":0,"size":10,"totalElements":0,"totalPages":0}}
STUDENT GET /students → 403 ACCESS_DENIED
STUDENT GET /virtual-readers → 403 ACCESS_DENIED
STUDENT POST /card-sessions → 403 ACCESS_DENIED
ADMIN   GET /students/999999 → 404 STUDENT_NOT_FOUND
ADMIN   POST /students (MSSV trùng E2E1203A) → 409 STUDENT_CODE_ALREADY_EXISTS
ADMIN   GET /card-sessions/00000000-…/status → 404 CARD_SESSION_NOT_FOUND
ADMIN   DELETE /card-sessions/00000000-… → 404 CARD_SESSION_NOT_FOUND
Sai mật khẩu GET /auth/me → 401 INVALID_CREDENTIALS
Không credentials GET /auth/me → 401 AUTHENTICATION_REQUIRED
```

**Dữ liệu MySQL:** Android không truy cập MySQL (quy tắc dự án). Việc ghi đã được xác nhận gián tiếp qua REST: bản ghi `id=3 E2E1203A` do Emulator tạo được đọc lại bằng curl với `classDepartment=CNTT-E2E-2` (giá trị sau PATCH) → đã lưu bền vững ở Backend. Backend log có `STUDENT_CODE_ALREADY_EXISTS` lúc 11:57:10 khớp thao tác A7.

**Dữ liệu thử nghiệm còn lại trong DB DEV:** student `id=3`, `E2E1203A`, "E2E Android Test" (hư cấu, không liên kết tài khoản). Không xoá (không có API xoá; quy tắc "không xóa").

## 4. PHẦN B — Card Session trên Emulator (Backend thật + JCIDE)

Chỉ đọc: Backend chỉ gửi SELECT + GET_STATUS (`CLA=80 INS=04`). **Không** ISSUE_CARD, VERIFY_PIN, APDU ghi, reset hay Terminate JCIDE.

| # | Thao tác | Request | Kết quả | Ảnh |
|---|---|---|---|---|
| C1 | Mở màn **Đầu đọc** (ADMIN) | `GET /virtual-readers` → 200 | 2 reader: `JAVACOS Virtual Contact Reader 0 · Có thẻ · đầu đọc của Backend`, `… Contactless Reader 1 · Không có thẻ · chưa cấu hình` | `C1_reader_list.png` |
| C2 | **Cắm thẻ · mở phiên** | `POST /card-sessions {readerName}` → 201 | `CONNECTED`, CardUID `0000000000000000`, Applet State **BLANK**, PIN tries **3**, PUK tries **5**, "Thẻ trắng · chưa phát hành", sinh viên "—", phiên `27877297…`. Không hiển thị dữ liệu bảo vệ (thông báo cần VERIFY_PIN) | `C2_connected.png` |
| C3 | **Đọc lại trạng thái** (~37 s sau C2) | `GET /card-sessions/{id}/status` → **`CARD_COMMUNICATION_FAILED`** (5xx; HTTP status chính xác không bắt được từ Emulator, hợp đồng: 502) | App hiện `ERROR`, "Mất liên lạc với thẻ. Phiên đã bị huỷ — cắm lại thẻ.", nút Chọn đầu đọc/Thử lại; bỏ phiên cục bộ (đúng thiết kế: lỗi transport → phiên huỷ) | `C3_refreshed.png` |
| C4 | **Thử lại** (mở phiên mới) | `POST /card-sessions` → 201 | `CONNECTED`, BLANK, PIN 3, PUK 5 | `C4_reopened.png` |
| C5 | **Rút thẻ · đóng phiên** | `DELETE /card-sessions/{id}` → 204 | "Đã rút thẻ · phiên đã đóng — Backend đã reset thẻ và giải phóng đầu đọc."; danh sách reader tải lại | `C5_ejected.png` |
| C6 | Lặp lại để kiểm tra C3: mở → đọc lại ngay (~20 s) | POST 201 → GET status **`CARD_COMMUNICATION_FAILED`** | Lỗi **tái hiện**; app xử lý giống C3. Dừng thử nghiệm reader | `C6_refresh_fail.png` |

### 4.1 Backend log (trích, đã che principal)

```
14:22:42.304 CardSessionManager: Card session 27877297-… opened on 'JAVACOS Virtual Contact Reader 0' by <admin>
14:23:19.642 PcscApduTransport : APDU CommandApdu[CLA=80 INS=04 P1=00 P2=00 Lc=0 Le=11] failed: CardException
14:23:19.787 CardSessionManager: Card session 27877297-… closed (transport failure IO_ERROR)
14:23:19.851 GlobalExceptionHandler: Business error CARD_COMMUNICATION_FAILED
14:24:21.430 CardSessionManager: Card session 1cb215b0-… opened on 'JAVACOS Virtual Contact Reader 0' by <admin>
14:24:50.317 CardSessionManager: Card session 1cb215b0-… closed (closed by <admin>)
14:25:45.897 CardSessionManager: Card session 422cbf33-… opened on 'JAVACOS Virtual Contact Reader 0' by <admin>
14:26:06.095 PcscApduTransport : APDU CommandApdu[CLA=80 INS=04 …] failed: CardException
14:26:06.126 CardSessionManager: Card session 422cbf33-… closed (transport failure IO_ERROR)
```

### 4.2 Reader đã được giải phóng

- 3 phiên mở / 3 phiên đóng trong log (1 do Android `DELETE`, 2 do Backend huỷ khi lỗi transport). Không còn phiên nào giữ reader.
- `GET /card-sessions/1cb215b0-…/status` và `…/27877297-…/status` → **404 `CARD_SESSION_NOT_FOUND`**.
- `GET /virtual-readers` sau cùng → 200, `Reader 0 cardPresent:true`; phiên mới mở được ngay sau Eject (C6) → không bị `CARD_READER_BUSY`.

### 4.3 Đánh giá

| Hạng mục | Kết quả |
|---|---|
| GET /virtual-readers (ADMIN 200, STUDENT 403) | **PASS** |
| Insert → POST 201, `sessionId`, BLANK, PIN 3, PUK 5 | **PASS** (2/2 lần trên Emulator) |
| Eject → DELETE 204, reader giải phóng | **PASS** |
| GET_STATUS lần 2 trong cùng phiên (`GET …/status`) | **FAIL — lỗi Backend/JCIDE**: `CardException` ở APDU INS=04 khi phiên PC/SC đã mở giữ lâu ~20–37 s; tái hiện 2/2. Android hiển thị lỗi và bỏ phiên đúng hợp đồng (502 = phiên bị huỷ) |
| 404 phiên không tồn tại / 403 STUDENT | **PASS** (curl) |
| 409 `CARD_READER_BUSY` | **NOT_RUN** (cần ADMIN thứ hai/phiên song song; không giữ reader thêm) |
| VERIFY_PIN / ISSUE_CARD | Không chạy (ngoài phạm vi, Backend chưa có) |

**Card Session tổng: PARTIAL PASS** (mở/đọc ban đầu/đóng PASS; đọc lại FAIL do Backend/JCIDE).

## 5. Bằng chứng (ảnh)

Ảnh nằm ngoài repo, không commit:
`C:\Users\Acer\AppData\Local\Temp\claude\44e1f5fcbf06c7a3\e4cb180f-be09-495c-b318-69e2c511c043\scratchpad\e2e\` — `A1…A7`, `B1`, `B2`, `C1…C6` (`.png`), `redacted\02_wrong_password.png`, `api_check.txt`.
- Ảnh màn Đăng nhập gốc đã **xoá**; chỉ giữ bản đã che dòng chú thích Demo (chứa PIN/PUK demo).
- Các ảnh khác không có mật khẩu/PIN/PUK (ô mật khẩu không được chụp khi có nội dung). Thư mục scratchpad có thể bị dọn khi khởi động lại — chép ra nếu cần lưu.

## 6. Lỗi/phát hiện

| ID | Mức | Mô tả | Chủ |
|---|---|---|---|
| E2E-01 | ~~Cao~~ **ĐÃ SỬA** (Backend `ab5b207`, retest PASS 15:57) | GET_STATUS lần 2 trong cùng Card Session luôn `CardException` (C3, C6) → nút "Đọc lại trạng thái" không dùng được; phiên bị huỷ. Cần Backend/Applet Agent điều tra (`PcscApduTransport`, kết nối PC/SC giữ lâu, hoặc JCIDE Virtual Reader) | Backend / Applet Agent |
| E2E-02 | Trung bình (bảo mật hiển thị) | Ở chế độ Remote, màn Đăng nhập vẫn hiện chú thích "Chế độ Demo" kèm PIN/PUK demo. Vi phạm quy tắc screenshot; không sửa trong lượt này (không viết chức năng mới) | Android (lượt sau) |
| E2E-03 | Thấp | Màn Đầu đọc ở Remote vẫn có dòng chân "Đầu đọc ảo — Chế độ Demo…" dù đang gọi Backend thật | Android (lượt sau) |
| E2E-04 | Thấp | Tổng quan thủ thư/Trang chủ sinh viên vẫn hiển thị số liệu mock (có banner "CHẾ ĐỘ MÔ PHỎNG") — đúng thiết kế, không phải lỗi tích hợp | — |
| ENV-01 | Môi trường | RAM host ~300–500 MB trống (Android Studio + IntelliJ); emulator từng ANR "System UI isn't responding" | Người dùng |

## 7. Chưa kiểm chứng

- Request sau đăng xuất không còn `Authorization`: chỉ kiểm qua UI (về Login, ô trống) và unit test `BasicAuthInterceptorTest`; **không** bắt gói HTTP thật.
- 401 giữa phiên (đổi/khoá tài khoản khi đang dùng) — không chạy.
- 409 `CARD_READER_BUSY`, `CARD_MISMATCH`, idle timeout 2 phút trên Emulator — không chạy.
- Ảnh đại diện (avatarUrl) khi tạo/sửa — không nhập.

## 8. Tính năng vẫn MOCK (Chế độ mô phỏng)

Sách, Thẻ (metadata, phát hành, PIN/PUK, hồ sơ/ảnh trên thẻ, gia hạn), Mượn/Trả, Ví/Nạp/Phạt, Giao dịch, Đối soát, số liệu Tổng quan/Trang chủ. VERIFY_PIN, ISSUE_CARD, GET_INFO chưa có API Backend.

## 9. Kết luận M1

| Phần | Nhãn |
|---|---|
| Auth (`GET /auth/me`, HTTP Basic, điều hướng role, đăng xuất) | **REAL BACKEND INTEGRATED** |
| Student Profile (`GET /students/me`) | **REAL BACKEND INTEGRATED** |
| ADMIN Student Management (list/search/filter/create/detail/patch/409) | **REAL BACKEND INTEGRATED** |
| Card Session (virtual-readers, POST, DELETE) | **REAL BACKEND INTEGRATED** · GET status đọc lại: **FAIL (E2E-01, Backend/JCIDE)** |

**M1 Android: READY có điều kiện** — luồng Android → REST → Spring Boot → CardGateway → JCIDE chạy thật cho Auth, Sinh viên và mở/đóng Card Session. Điều kiện còn lại: E2E-01 (Backend/Applet) để "Đọc lại trạng thái" hoạt động; E2E-02 nên sửa trước khi chụp ảnh demo. **Không** gắn nhãn E2E PASS toàn phần cho Card Session.

## 10. Cập nhật sau retest (15:54–15:59)

| Hạng mục | Trước (14:22–14:26, Backend `bf094e5`) | Sau (Backend `ab5b207`) |
|---|---|---|
| GET status đọc lại trong cùng phiên | FAIL 2/2 (`CARD_COMMUNICATION_FAILED`) | **PASS 3/3** (200, SW 9000; nghỉ 34/59/91 s) |
| Insert / Eject / Insert lại | PASS | **PASS** (201 / 204 / 201 / 204) |
| Session leak | Không | Không (5 opened / 5 closed, 404 cho phiên đã đóng) |
| Card Session tổng | PARTIAL PASS | **PASS** |
| Kết luận M1 | READY có điều kiện | **M1 Android PASS** |

Vấn đề còn lại trước M2: xem §7 của `M1_ANDROID_FINAL_RETEST.md` (E2E-02, E2E-03 vẫn mở).
