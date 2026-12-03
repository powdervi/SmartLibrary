# M1 — ANDROID FINAL REAL E2E RETEST (Card Reader)

> **Ngày:** 2026-12-03, 15:38–16:00 (+07). **Tác giả:** Android Agent.
> **Mục tiêu:** nghiệm thu luồng Android → Spring Boot → PC/SC → JCIDE → GET_STATUS, đọc nhiều lần trong một phiên.
> **Kết quả: PASS.** E2E-01 (`CARD_COMMUNICATION_FAILED` khi đọc lại) **không còn** sau bản sửa Backend P0. Android **không sửa code**.
> Không chứa mật khẩu, PIN, PUK hay `Authorization`. `requestId` chỉ ghi 8 ký tự đầu (dùng để đối chiếu log).

## 1. Phiên bản

| Thành phần | Giá trị | Cách xác minh |
|---|---|---|
| Backend | Git **`ab5b207`** "Take PC/SC exclusive access per APDU sequence, not per card session (P0)". PID **41540**, khởi động 15:25:27 | `logs/backend-dev.pid` = PID giữ `0.0.0.0:8080` và `[::]:8080` (chỉ **một** instance; Android không khởi động thêm). `target/SmartLibrary-0.0.1-SNAPSHOT.jar` build 15:24:30, sau lần sửa source cuối (`PcscApduTransport.java` 15:23:41). `git status src` sạch. Log có dòng `PC/SC exclusive BEGIN/END` (chỉ có ở bản sửa) |
| Backend fix report | `SmartLibrary/docs/handoffs/M1_BACKEND_PCSC_SESSION_FIX_RESULT.md` (15:34) | Đã đọc |
| Android | nhánh `feature/m1-android-backend-integration`, code tại `045472a` (Card Session); APK debug đã cài từ trước (không đổi code từ đó). Docs HEAD trước retest: `a843581` | `pm list packages` → `com.smartlibrary.app` |
| Emulator | `Pixel_4_XL`, Android 13, `emulator-5554`, headless `-memory 1536` | Boot ~60 s. Có ANR SystemUI do host thiếu RAM (§5) |
| Tài khoản | ADMIN `dev.admin` (mật khẩu đọc từ `C:\Users\Acer\.smartlib-e2e.env`, không in, `unset` ngay sau khi nhập) | — |
| Reader | `JAVACOS Virtual Contact Reader 0`, có thẻ BLANK | Trước retest: log Backend 3 mở / 3 đóng (không phiên nào đang mở), `GET /virtual-readers` `cardPresent:true`. Báo cáo Backend: reader rảnh. Lệnh retest của Project Lead cho phép dùng reader. Không chạy probe/console nào vào Reader 0 |

## 2. Kịch bản và kết quả (Emulator, thao tác qua adb)

Giờ "bấm" = lúc chạm nút trên Emulator. Giờ Backend = log `backend-dev.log`. HTTP status: app chỉ vào trạng thái CONNECTED/hiển thị dữ liệu khi nhận 2xx (`RemoteCalls`); mã cụ thể theo hợp đồng (POST 201, GET 200, DELETE 204). Không bắt gói HTTP từ Emulator.

| # | Thao tác (bấm) | Request · requestId | Backend (giờ, kết quả) | Hiển thị trên Emulator | Ảnh |
|---|---|---|---|---|---|
| 1 | Đăng nhập ADMIN | `GET /auth/me` → 200 | — | "Smart Library · Thủ thư" | — |
| 2 | Mở màn **Đầu đọc** | `GET /virtual-readers` → 200 | — | Reader 0 "Có thẻ · đầu đọc của Backend", Reader 1 "Không có thẻ · chưa cấu hình" | `R1_readers.png` |
| 3 | **Insert** (15:54:48) | `POST /card-sessions` → **201** · `a94cad8d` | 15:54:54 phiên `8dd2fd48…` opened; SELECT `A4` SW 9000; GET_STATUS `04` 11 byte SW 9000; exclusive END | `CONNECTED`, CardUID `0000000000000000`, **BLANK**, PIN **3**, PUK **5**, phiên `8dd2fd48…` | `R2_insert.png` |
| 4 | **GET_STATUS ngay** (15:55:22) | `GET …/status` → **200** · `d11108de` | 15:55:28 GET_STATUS SW 9000 (34 s sau POST) | `CONNECTED`, BLANK, Đọc lúc 15:55 | `R3_get_0s.png` |
| 5 | Chờ 30 s → **GET_STATUS** (15:56:21) | → **200** · `c93a3bc7` | 15:56:27 SW 9000 (59 s sau lần trước) | `CONNECTED`, BLANK, Đọc lúc 15:56 | `R4_get_30s.png` |
| 6 | Chờ 60 s → **GET_STATUS** (15:57:53) | → **200** · `31ace510` | 15:57:58 SW 9000 (**91 s** sau lần trước, < idle 120 s) | `CONNECTED`, BLANK, PIN 3, PUK 5, Đọc lúc 15:57 | `R5_get_60s.png` |
| 7 | **Eject** (15:58:25) | `DELETE /card-sessions/8dd2fd48…` → **204** · `58a98edd` | 15:58:29 `closed (closed by <admin>)` | `NO CARD`, "Đã rút thẻ · phiên đã đóng" | `R6_eject.png` |
| 8 | **Insert lại** (15:58:45) | `POST` → **201** · `3952a359` | 15:58:49 phiên `170d75e3…` opened (không `CARD_READER_BUSY`) | `CONNECTED`, BLANK, PIN 3, PUK 5 | `R7_reinsert.png` |
| 9 | **Eject** (15:59:14) | `DELETE` → **204** · `5a97a5c1` | 15:59:19 `closed (closed by <admin>)` | `NO CARD`, "Đã rút thẻ · phiên đã đóng" | `R8_eject2.png` |

Khoảng cách 4–6 s giữa lúc bấm và log Backend là độ trễ của Emulator (host thiếu RAM), không phải độ trễ của Backend: mỗi đơn vị exclusive chỉ kéo dài **2–87 ms**.

### 2.1 Kết quả từng lần GET_STATUS

| Lần | Trong phiên | Cách lần dùng trước | HTTP | SW | appletState | PIN / PUK |
|---|---|---|---|---|---|---|
| (trong POST) | `8dd2fd48` | — | 201 | 9000 | BLANK | 3 / 5 |
| 1 (ngay) | `8dd2fd48` | 34 s | 200 | 9000 | BLANK | 3 / 5 |
| 2 (+30 s) | `8dd2fd48` | 59 s | 200 | 9000 | BLANK | 3 / 5 |
| 3 (+60 s) | `8dd2fd48` | 91 s | 200 | 9000 | BLANK | 3 / 5 |
| (trong POST lại) | `170d75e3` | — | 201 | 9000 | BLANK | 3 / 5 |

### 2.2 Log Backend (trích, principal đã che)

```
15:54:54.036 [a94cad8d] Card session 8dd2fd48-… opened on 'JAVACOS Virtual Contact Reader 0' by <admin>
15:54:54.038 [a94cad8d] PC/SC exclusive BEGIN
15:54:54.079 [a94cad8d] APDU CLA=00 INS=A4 P1=04 P2=00 Lc=6 -> len=0 SW=9000
15:54:54.123 [a94cad8d] APDU CLA=80 INS=04 Le=11 -> len=11 SW=9000
15:54:54.125 [a94cad8d] PC/SC exclusive END (card left as is)
15:55:28.485 [d11108de] BEGIN · 15:55:28.518 INS=04 len=11 SW=9000 · 15:55:28.520 END
15:56:27.115 [c93a3bc7] BEGIN · 15:56:27.148 INS=04 len=11 SW=9000 · 15:56:27.150 END
15:57:58.285 [31ace510] BEGIN · 15:57:58.309 INS=04 len=11 SW=9000 · 15:57:58.310 END
15:58:29.836 [58a98edd] Card session 8dd2fd48-… closed (closed by <admin>)
15:58:49.607 [3952a359] Card session 170d75e3-… opened …; A4 SW=9000; 04 len=11 SW=9000; END
15:59:19.304 [5a97a5c1] Card session 170d75e3-… closed (closed by <admin>)
```

Trong khoảng 15:54–15:59: **0** dòng WARN/ERROR, **0** `CARD_COMMUNICATION_FAILED`, **0** `SCARD_*`.

## 3. Kiểm tra yêu cầu

| Yêu cầu | Kết quả |
|---|---|
| Không còn `CARD_COMMUNICATION_FAILED` | **PASS**: 3/3 lần đọc lại trả 200, SW 9000 (trước bản sửa: 2/2 lần lỗi) |
| Không mất phiên khi đang dùng hợp lệ | **PASS**: cùng phiên `8dd2fd48` trong 3 phút 35 giây (15:54:54 → 15:58:29), khoảng nghỉ dài nhất 91 s |
| Không hiển thị dữ liệu bảo vệ trước VERIFY_PIN | **PASS**: màn chỉ hiện CardUID, appletState, số lần thử PIN/PUK và tra MySQL ("Thẻ trắng · chưa phát hành", Sinh viên "—"). Không có sách mượn, số dư, nợ hay hồ sơ trên thẻ; không có nút nhập PIN ở chế độ Remote |
| Không APDU ghi | **PASS**: log chỉ có `INS=A4` (SELECT) ×2 và `INS=04` (GET_STATUS) ×5. Không ISSUE_CARD/VERIFY_PIN, không reset/Terminate JCIDE |
| Không session leak | **PASS**: toàn bộ log Backend 5 opened / 5 closed. Sau retest, `GET …/8dd2fd48…/status` và `…/170d75e3…/status` → **404 `CARD_SESSION_NOT_FOUND`**; `GET /virtual-readers` → 200, Reader 0 `cardPresent:true`. Insert lại ngay sau Eject → 201 (reader đã được giải phóng) |
| Android đóng mọi Card Session khi kết thúc | **PASS**: cả 2 phiên Android đóng bằng `DELETE` (closed by client) |

## 4. Screenshot

Lưu ngoài repo, không commit:
`C:\Users\Acer\AppData\Local\Temp\claude\44e1f5fcbf06c7a3\e4cb180f-be09-495c-b318-69e2c511c043\scratchpad\e2e\retest\` — `R1_readers` … `R8_eject2` (`.png`) và `run.txt` (log thao tác có giờ).
Các ảnh này **không** chụp màn Đăng nhập, không có mật khẩu/PIN/PUK, nên không cần che. Thư mục scratchpad có thể bị dọn khi khởi động lại; chép ra nếu cần lưu.

## 5. Sự cố trong lúc retest

- **ENV-01 (RAM):** lần chạy đầu (15:44) Emulator bị ANR "System UI isn't responding" ngay sau boot (host còn khoảng 500 MB trống; Android Studio và IntelliJ đang mở). Script không tìm thấy màn Đăng nhập nên **không gửi request nào tới Backend**: số phiên trong log trước và sau lần đó đều là 3/3. Đã chọn "Close app" để Android khởi động lại SystemUI, sau đó chạy lại toàn bộ kịch bản (§2).
- Không phát hiện lỗi thuộc Android, nên **không sửa code**.

## 6. Kết luận

**M1 Android: PASS.** Luồng Android → REST → Spring Boot → PC/SC → JCIDE → GET_STATUS chạy thật trên Emulator, đọc nhiều lần trong một phiên (khoảng nghỉ tới 91 s), Insert/Eject/Insert lại đúng, reader được giải phóng, không leak phiên.

## 7. Vấn đề còn lại trước M2

| # | Vấn đề | Chủ | Mức |
|---|---|---|---|
| 1 | **E2E-02:** màn Đăng nhập ở chế độ Remote vẫn hiện chú thích Demo kèm PIN/PUK demo. Cần ẩn khi `REMOTE_AUTH=true` trước khi chụp ảnh demo/báo cáo | Android | Trung bình |
| 2 | **E2E-03:** màn Đầu đọc ở Remote vẫn có dòng chân "Đầu đọc ảo — Chế độ Demo…" | Android | Thấp |
| 3 | Chưa chạy trên Emulator: idle timeout > 120 s → 404 → app mở lại phiên; 409 `CARD_READER_BUSY` (cần ADMIN/phiên thứ hai); `CARD_MISMATCH`. Backend đã kiểm bằng REST | Android | Thấp |
| 4 | VERIFY_PIN → GET_INFO qua nhiều request (P-1 của Backend): chưa có API, cần thẻ ACTIVE (sau ISSUE_CARD) | Backend / Applet / Project Lead | M2 |
| 5 | Chương trình ngoài Backend có thể SELECT hoặc reset thẻ giữa hai request (P-2). Quy tắc vận hành: không chạy probe/console vào Reader 0 khi app đang dùng | Vận hành | Thấp |
| 6 | Host thiếu RAM: Emulator dễ ANR. Nên đóng Android Studio khi chạy E2E headless | Người dùng | Môi trường |
| 7 | Lint chưa chạy; chưa có test instrumented/Espresso; E2E hiện bằng script adb | Android | P1 |
| 8 | Dữ liệu thử `E2E1203A` (student id 3) còn trong DB DEV | Backend/Project Lead | Thấp |
| 9 | Nhánh `feature/m1-android-backend-integration` chưa push/merge (chờ người dùng yêu cầu) | Người dùng | — |
| 10 | Các module vẫn MOCK: Sách, Thẻ (metadata/phát hành/PIN/PUK/ảnh/gia hạn), Mượn/Trả, Ví, Giao dịch, Đối soát, số liệu Dashboard | M2+ | — |
