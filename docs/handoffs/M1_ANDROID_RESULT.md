# M1 ANDROID RESULT — SMART LIBRARY

> **Ngày:** 03/12/2026 · **Nhánh:** `feature/m1-android-backend-integration` (local, **chưa push**)
> **Phạm vi:** M0/M1 — bảo toàn code, kiểm thử Phase 1 với Backend thật, tích hợp Card Session đọc trạng thái.
> **Hợp đồng đã đối chiếu (chỉ đọc):** Backend `docs/contracts/REST_API_CONTRACT_CURRENT.md` (03/12), `CardSessionController`, `cardgateway/dto/*`, `CardSessionService`, `CardSessionManager`, `ErrorCode`, `SecurityConfig`.
> **Nhãn kiểm thử:** *MockWebServer PASS* ≠ *Backend thật PASS* ≠ *Emulator UI PASS*.

---

## 1. Kết luận nhanh

| Mục tiêu | Kết quả |
|---|---|
| Bảo toàn code | ✅ Nhánh mới + 3 commit local. Không push, không reset/clean |
| Auth/Students với Backend thật | ❌ **Chưa kiểm thử được.** Backend không khởi động: MySQL từ chối đăng nhập (`ErrorCode 1045, Access denied`) — máy không có biến `DB_USERNAME`/`DB_PASSWORD` đúng |
| Card Session (code) | ✅ Đã code: chọn Virtual Reader, Insert → `POST`, lưu `sessionId`, hiển thị CardUID/Applet State/PIN tries/PUK tries, Eject → `DELETE`, xử lý lỗi, vòng đời phiên. Demo Mode giữ nguyên |
| Card Session (test) | ✅ MockWebServer 17/17 + vòng đời 17/17. ❌ Backend thật · ❌ Emulator |
| Mục tiêu "mở/đóng một Card Session thật" | ❌ **Chưa đạt** — blocker môi trường (§6) |

**Không có API nào đã được gọi tới Backend thật trong M1.** Mọi nhãn ở mức `IMPLEMENTED — UNVERIFIED REAL BACKEND`.

---

## 2. TASK 1 — Bảo toàn code

| Bước | Kết quả |
|---|---|
| Git status ban đầu | `main`, 45 M + 1 D + 1 A (spec do người dùng stage) + 26 untracked |
| Nhánh | `feature/m1-android-backend-integration` (tạo từ `main` @ `b102336`) |
| Commit 1 `c1df9ea` | **UI sync** (02/12): Card Reader UI, CardDetail/CardEdit/Renew/Borrow/MyCard, `CardViewModel`, `ReaderDeviceViewModel`, `PhotoCompressor`, `PhotoViewModel`, `CardProtectedData`, drawable, `ANDROID_FUNCTIONAL_AUDIT.md` (23 file) |
| Commit 2 `195c57d` | **Phase 1 Remote Integration**: Auth + Students REST, networking, Gradle flags, network security, test MockWebServer, các file dùng chung (`strings.xml`, `Fmt`, `RepositoryProvider`, `MockBackend`…) (50 file) |
| Commit 3 `8dc55e5` | **Docs**: `AGENTS.md`, `SMART_LIBRARY_MASTER_SPEC_v1_0.md`, `docs/*` (gồm `handoffs/ANDROID_STATE_SYNC_REPORT.md`) |
| Kiểm tra secrets | Không có `local.properties`, keystore, `.env` trong commit |
| Build + test sau commit | `./gradlew assembleDebug testDebugUnitTest --rerun-tasks` → BUILD SUCCESSFUL, **39/39** (chạy thật 10:40) |

Ghi chú: file dùng chung giữa hai đợt nằm ở commit 2, nên commit 1 **có thể không build độc lập**; HEAD build được.

Thay đổi M1 (Card Session + docs) **chưa commit** — chờ người dùng cho phép (§8).

---

## 3. TASK 2 — Auth/Students với Backend thật

| Bước | Lệnh / bằng chứng | Kết quả |
|---|---|---|
| Backend đang chạy? | `curl http://localhost:8080/api/v1/auth/me` | `000` — không có tiến trình nghe cổng 8080 |
| MySQL | `netstat` | Đang chạy (cổng 3306, 33060) |
| JCIDE / PC/SC | tiến trình `JCIDE` đang chạy; dịch vụ `SCardSvr` Running | Có vẻ sẵn sàng (chưa kiểm chứng qua Backend) |
| Jar Backend | `target/SmartLibrary-0.0.1-SNAPSHOT.jar` build 03/12 10:37, có `CardSessionController` | Có sẵn — **không sửa, không build lại** |
| Thử khởi động | `SMARTLIB_PCSC_ENABLED=true java -Xmx384m -jar …` (JDK 21) | ❌ Dừng khi khởi tạo: `HHH000247 ErrorCode 1045 SQLState 28000 — Access denied for user … (using password: YES)` |
| Emulator | `adb devices` → `emulator-5554 offline`; RAM trống khoảng 1 GB | ❌ Không khởi động lại emulator (thiếu RAM, và không có Backend để test) |

**Các ca chưa kiểm thử với Backend thật/emulator:** Login ADMIN, Login STUDENT, điều hướng theo role, sai mật khẩu, `GET /students/me`, ADMIN tìm/thêm/sửa/xem sinh viên.

| Loại | Auth/Students |
|---|---|
| MockWebServer PASS | ✅ 31 test (RemoteAuth 12, RemoteStudent 15, BasicAuthInterceptor 4) |
| Backend thật PASS | ❌ Chưa chạy |
| Emulator UI PASS | ❌ Chưa chạy |

Agent **không** đoán mật khẩu DB, **không** tạo tài khoản, **không** bật bootstrap admin, **không** sửa MySQL.

---

## 4. TASK 3 — Card Session

### 4.1 Hợp đồng đã dùng (đúng theo source Backend)

| Endpoint | Request | Response | Lỗi xử lý ở Android |
|---|---|---|---|
| `GET /api/v1/virtual-readers` | — | `[{name, cardPresent, configured}]` (`[]` khi PC/SC tắt) | danh sách rỗng → cảnh báo "PC/SC tắt hoặc JCIDE chưa chạy" |
| `POST /api/v1/card-sessions` | `{readerName}` (bỏ trường null; chưa dùng `cardId`) | 201 `{sessionId, readerName, connectionStatus, idleExpiresAt, status}` | 409 `CARD_READER_BUSY`, `CARD_NOT_PRESENT`, `CARD_MISMATCH`; 404 `CARD_READER_NOT_FOUND`, `CARD_NOT_FOUND`; 503 `CARD_READER_UNAVAILABLE`; 504 `CARD_TIMEOUT`; 502 `CARD_*`; 401/403; mạng |
| `GET /api/v1/card-sessions/{id}/status` | — | `{cardUid, appletState, pinTriesLeft, pukTriesLeft, readAt, cardId, studentId}` | 404 `CARD_SESSION_NOT_FOUND` (hết hạn/đã đóng/ADMIN khác) → bỏ phiên; 409 `CARD_MISMATCH` → bỏ phiên; 409 `CARD_READER_BUSY` → giữ phiên + báo; 5xx → bỏ phiên; mạng → giữ phiên + báo |
| `DELETE /api/v1/card-sessions/{id}` | header Authorization chụp **lúc gọi** | 204 | 404 → im lặng (đã đóng); lỗi khác → đóng cục bộ + báo "Backend tự đóng sau 2 phút" |

### 4.2 Kiến trúc

```
ReaderFragment ─▶ ReaderDeviceViewModel (Activity-scoped)
                    ├─ Remote: CardSessionLifecycle ─▶ CardSessionRepository ─▶ RemoteCardSessionRepository ─▶ Retrofit (Basic)
                    └─ Demo:   CardPicker + cards() mock (không đổi)
```

- Cờ mới: Gradle `smartlib.remoteCardSession` (mặc định `true`) → `BuildConfig.REMOTE_CARD_SESSION` → `ApiConfig.REMOTE_CARD_SESSION` (cần `remoteAuth=true`). `-Psmartlib.remoteAuth=false` = Demo hoàn toàn.
- `CardSessionLifecycle` (Java thuần): phase `IDLE → OPENING → CONNECTED → CLOSING → CLOSED`, `FAILED`.
  - Tối đa **một phiên và một request** tới đầu đọc tại một thời điểm (bấm Insert/Đọc lại nhiều lần không gửi thêm).
  - **Không polling, không retry tự động.**
  - Rút thẻ khi POST đang chạy → phiên trả về muộn bị **DELETE ngay** (không để phiên mồ côi giữ đầu đọc).
  - Callback cũ (sau Eject) bị bỏ qua nhờ bộ đếm generation.
- Vòng đời phiên theo màn hình/ứng dụng:
  - **Eject** (người dùng chủ động) → `DELETE`.
  - **Đăng xuất** → `BaseFragment.logout()` gọi `device().reset()` **trước** `auth().logout()`, nên `DELETE` vẫn mang credentials.
  - **Huỷ Activity** (`onCleared`) → `DELETE` best-effort.
  - **401 toàn cục** (`MainActivity.onSessionExpired`) → bỏ phiên cục bộ (không còn credentials; Backend tự đóng sau 2 phút idle).
  - Rời màn Reader **không** đóng phiên (ViewModel dùng chung Activity, giống thẻ còn cắm); Backend tự đóng sau 2 phút không dùng.

### 4.3 Màn hình `reader` (Remote)

- **Chọn đầu đọc:** danh sách từ `/virtual-readers` (tên, có/không thẻ, có phải đầu đọc Backend cấu hình). Chỉ đầu đọc `configured` bấm được; mặc định chọn sẵn đầu đọc này. Có nút "Tải lại" và "Cắm thẻ · mở phiên".
- **CONNECTED:**
  - Khối "JAVA CARD · GET_STATUS": CardUID, Applet State (màu theo BLANK/ACTIVE/PIN_BLOCKED/DESTROYED), PIN tries, PUK tries.
  - Khối "BACKEND · MYSQL": cardId (hoặc "Thẻ trắng · chưa phát hành" / "Chưa đăng ký"), studentId, thời điểm đọc, phiên (8 ký tự đầu), đầu đọc, hạn idle.
  - Khung khóa: "dữ liệu bảo vệ chỉ đọc sau VERIFY_PIN — Backend chưa có API" → **không** hiển thị dữ liệu bảo vệ, **không** có nút PIN.
  - Nút: "Rút thẻ · đóng phiên", "Đọc lại trạng thái".
- **ERROR:** thông điệp tiếng Việt + mã lỗi Backend; nút "Chọn đầu đọc" / "Thử lại".
- Không có lối sang Mượn/Trả/Nạp/Phát hành/Chi tiết thẻ (các luồng đó còn mock).
- Banner "CHẾ ĐỘ MÔ PHỎNG" ẩn ở màn này khi Remote.
- Không APDU, không NFC, không WebSocket.

---

## 5. TASK 4 — Kiểm thử

| Loại | Lệnh | Kết quả |
|---|---|---|
| Build Remote | `./gradlew assembleDebug` | ✅ BUILD SUCCESSFUL (`BuildConfig.REMOTE_CARD_SESSION = true`) |
| Compile Demo | `./gradlew -Psmartlib.remoteAuth=false compileDebugJavaWithJavac` | ✅ |
| Unit + Mock HTTP | `./gradlew testDebugUnitTest` | ✅ **73/73** (10:52) — LibraryRules 6, RemoteAuth 12, RemoteStudent 15, **RemoteCardSession 17**, **CardSessionLifecycle 17**, BasicAuthInterceptor 4, FmtIso 2 |
| Backend thật | — | ❌ Không chạy (Backend không khởi động) |
| Emulator UI | — | ❌ Không chạy (emulator offline, RAM ~1 GB) |
| Lint | — | ❌ Không chạy (đã từng treo do RAM) — **không kết luận PASS** |

**`RemoteCardSessionRepositoryTest` (MockWebServer, JSON từ Contract §5):**
- `readers`: parse danh sách; danh sách rỗng khi PC/SC tắt.
- `open`: 201 parse đủ trường; body chỉ có `readerName` hoặc `{}`; 409 BUSY / NOT_PRESENT; 404 READER_NOT_FOUND; 503 UNAVAILABLE; 403; thiếu `sessionId` → BAD_RESPONSE.
- `status`: path đúng, parse thẻ đã đăng ký; 404 hết hạn; 401 làm hết phiên đăng nhập; mất mạng.
- `close`: 204; chụp credentials lúc gọi (đăng xuất ngay sau vẫn gửi header); 404; 401 **không** làm hết phiên.

**`CardSessionLifecycleTest`:**
- Mở thành công lưu `sessionId`; mở hai lần chỉ gửi 1 POST; mở lỗi.
- Rút khi đang mở → DELETE phiên trả muộn.
- Eject: 204 / 404 / mất mạng.
- Refresh: cập nhật trạng thái, chặn refresh đồng thời; 404/409 MISMATCH/504/401/403 → bỏ phiên; mạng/BUSY → giữ phiên.
- Kết quả trễ sau Eject bị bỏ qua; `release` gửi DELETE; `dropLocal` không gửi.

---

## 6. Blockers

| # | Blocker | Ảnh hưởng | Ai gỡ |
|---|---|---|---|
| BL-1 | Backend không khởi động: thiếu/sai `DB_USERNAME`/`DB_PASSWORD` cho MySQL local | Không kiểm thử thật được Auth/Students/Card Session | Người dùng/Backend: đặt biến môi trường (không ghi vào repo), hoặc chạy Backend từ IntelliJ |
| BL-2 | Chưa có tài khoản test ADMIN + STUDENT bàn giao cho Android | Không login được | Backend (bàn giao ngoài repo) |
| BL-3 | Emulator `offline`, RAM trống ~1 GB | Không chạy UI test | Người dùng: đóng ứng dụng nặng, cold-boot AVD (`Pixel_9_Pro_XL`/`QA_API33`) |
| BL-4 | Card Session thật cần `SMARTLIB_PCSC_ENABLED=true` + thẻ trong `JAVACOS Virtual Contact Reader 0` | Không có thẻ → `CARD_NOT_PRESENT` | Người dùng/Applet |

**Gỡ BL-1..4 xong, chạy:** Backend (`SMARTLIB_PCSC_ENABLED=true`) → cài `app-debug.apk` lên emulator → đăng nhập ADMIN → tab Đầu đọc → Cắm thẻ → Đọc lại → Rút thẻ. Ghi log/screenshot, cập nhật nhãn `REAL BACKEND INTEGRATED`.

---

## 7. Trả lời yêu cầu báo cáo

- **API đã gọi Backend thật:** **không có** (0/10).
- **API đã code + Mock HTTP test:** 10 — `auth/me`, `students/me`, `students` GET/POST, `students/{id}` GET/PATCH, `virtual-readers`, `card-sessions` POST, `card-sessions/{id}/status`, `card-sessions/{id}` DELETE.
- **Screen đã hoạt động với REST (chưa xác minh thật):** `login`, `studentProfile`, `adminProfile`, `patrons`, `patronDetail` (hồ sơ), `patronForm`, **`reader` (mới)** = 7/40.
- **Mock còn tồn tại:** 31 màn — metadata thẻ, phát hành, PIN/PUK, gia hạn, hồ sơ/ảnh thẻ, sách, mượn/trả, ví, giao dịch, đối soát. Đầu đọc mock giữ cho Chế độ Demo.
- **Backend cần hoàn thành tiếp:**
  1. Hướng dẫn chạy local + bàn giao tài khoản test (ngoài repo).
  2. `POST /card-sessions/{id}/verify-pin`, `GET /card-sessions/{id}/profile`.
  3. Chốt DTO/ErrorCode của `POST /cards/issue`.
  4. (Tuỳ chọn) trả `studentCode`/`fullName` cùng `ChipStatusResponse`, để Android không phải gọi thêm `GET /students/{id}` khi đang giữ đầu đọc.

### File đã thay đổi trong M1 (chưa commit)

| Loại | File |
|---|---|
| Mới — model | `model/CardSession.java`, `model/ChipStatus.java`, `model/VirtualReader.java` |
| Mới — DTO | `network/dto/CardSessionResponse.java`, `ChipStatusResponse.java`, `OpenCardSessionRequest.java`, `VirtualReaderResponse.java` |
| Mới — repository | `repository/CardSessionRepository.java`, `repository/remote/RemoteCardSessionRepository.java` |
| Mới — logic | `viewmodel/CardSessionLifecycle.java` |
| Mới — test | `test/.../repository/remote/RemoteCardSessionRepositoryTest.java`, `test/.../viewmodel/CardSessionLifecycleTest.java` |
| Sửa | `app/build.gradle.kts` (cờ), `network/ApiConfig.java`, `network/ApiService.java` (+4 endpoint), `repository/RepositoryProvider.java` (`cardSessions()`), `repository/remote/RemoteCalls.java` (`enqueueNoContent`, thông điệp lỗi thẻ), `viewmodel/ReaderDeviceViewModel.java` (nhánh Remote), `ui/admin/card/ReaderFragment.java` (panel Remote), `ui/BaseFragment.java` (thứ tự logout), `MainActivity.java` (bỏ phiên khi 401, banner) |
| Docs | `docs/ANDROID_IMPLEMENTATION_STATUS.md`, `ANDROID_API_INVENTORY.md`, `ANDROID_SCREEN_FLOW_MAP.md`, `ANDROID_PROJECT_CONTEXT.md`, `AGENTS.md`, file này |

---

## 8. Việc tiếp theo

1. **Người dùng:** cho phép commit M1 lên nhánh hiện tại; cung cấp cách chạy Backend local (biến môi trường DB) và tài khoản test.
2. Chạy lại M1 với Backend thật + JCIDE + emulator (§6), ghi bằng chứng.
3. M4: metadata thẻ `/cards*` (MySQL, không cần Simulator); dùng `cardId` khi mở phiên từ màn chi tiết thẻ.
4. M7: VERIFY_PIN + GET_INFO trên cùng `sessionId` khi Backend có API.
