package com.smartlibrary.app.network;

import com.smartlibrary.app.BuildConfig;

/**
 * Chọn nguồn dữ liệu theo từng module. Cờ REMOTE_* lấy từ Gradle property
 * ({@code smartlib.remoteAuth}, {@code smartlib.remoteStudents}); xem app/build.gradle.kts.
 */
public final class ApiConfig {
    /**
     * true = các module CHƯA có Backend (Sách, Thẻ, Mượn/Trả, Ví, Giao dịch, Đối soát) dùng Mock
     * Repository (Chế độ mô phỏng). Không ảnh hưởng Auth/Sinh viên.
     */
    public static final boolean USE_MOCK = true;

    /** Auth qua REST: GET /api/v1/auth/me với HTTP Basic. false = đăng nhập demo. */
    public static final boolean REMOTE_AUTH = BuildConfig.REMOTE_AUTH;

    /** Module Sinh viên (/api/v1/students) qua REST. Cần REMOTE_AUTH vì API yêu cầu HTTP Basic. */
    public static final boolean REMOTE_STUDENTS = BuildConfig.REMOTE_AUTH && BuildConfig.REMOTE_STUDENTS;

    /** Đầu đọc ảo qua Card Session REST (/api/v1/virtual-readers, /card-sessions). Chỉ ADMIN; cần REMOTE_AUTH. */
    public static final boolean REMOTE_CARD_SESSION = BuildConfig.REMOTE_AUTH && BuildConfig.REMOTE_CARD_SESSION;
    /** M2 draft: VERIFY_PIN + GET_INFO trên Card Session (cần Card Session Remote). */
    public static final boolean REMOTE_CARD_PIN = REMOTE_CARD_SESSION && BuildConfig.REMOTE_CARD_PIN;
    /** M2 v1.0: POST /cards/issue + reconcile (Backend 6ca55a2). */
    public static final boolean REMOTE_CARD_ISSUE = REMOTE_CARD_SESSION && BuildConfig.REMOTE_CARD_ISSUE;
    /** Cấp tài khoản STUDENT (POST /api/v1/users, ADMIN). Cần module Sinh viên Remote (hồ sơ thật để liên kết). */
    public static final boolean REMOTE_USERS = REMOTE_STUDENTS && BuildConfig.REMOTE_USERS;
    /** M3-PIN-B1: POST /card-sessions/{id}/change-pin (Backend 993c3bf). Cần VERIFY_PIN Remote (cùng Card Session). */
    public static final boolean REMOTE_CARD_PIN_CHANGE = REMOTE_CARD_PIN && BuildConfig.REMOTE_CARD_PIN_CHANGE;
    /** M3 FINAL: UNBLOCK (PUK), SET_INFO, SET_PHOTO/GET_PHOTO qua REST — mỗi chức năng một cờ, đều cần VERIFY_PIN Remote. */
    public static final boolean REMOTE_CARD_UNBLOCK = REMOTE_CARD_PIN && BuildConfig.REMOTE_CARD_UNBLOCK;
    public static final boolean REMOTE_CARD_PROFILE = REMOTE_CARD_PIN && BuildConfig.REMOTE_CARD_PROFILE;
    public static final boolean REMOTE_CARD_PHOTO = REMOTE_CARD_PIN && BuildConfig.REMOTE_CARD_PHOTO;

    /** Địa chỉ Backend (debug mặc định http://10.0.2.2:8080/ = máy host của emulator). */
    public static final String BASE_URL = BuildConfig.API_BASE_URL;

    private ApiConfig() {}

    /** Base URL đã kiểm tra: bản release bắt buộc HTTPS. */
    public static String baseUrl() {
        if (!BuildConfig.DEBUG && !BASE_URL.startsWith("https://")) {
            throw new IllegalStateException("Release build phải dùng HTTPS");
        }
        return BASE_URL;
    }
}
