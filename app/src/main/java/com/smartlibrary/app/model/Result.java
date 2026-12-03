package com.smartlibrary.app.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Kết quả một lời gọi Backend: dữ liệu hoặc mã lỗi + thông điệp tiếng Việt. */
public final class Result<T> {
    public static final String WRONG_PIN = "WRONG_PIN";
    public static final String PIN_BLOCKED = "PIN_BLOCKED";
    public static final String WRONG_PUK = "WRONG_PUK";
    public static final String CARD_CANCELLED = "CARD_CANCELLED";
    public static final String CARD_STATE = "CARD_STATE";
    public static final String INVALID = "INVALID";
    public static final String NOT_ELIGIBLE = "NOT_ELIGIBLE";
    public static final String AUTH_REQUIRED = "AUTH_REQUIRED";
    public static final String NO_RESPONSE = "NO_RESPONSE";
    public static final String UNKNOWN_RESULT = "UNKNOWN_RESULT";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String LOGIN = "LOGIN";
    /** Không kết nối được Backend (lỗi mạng/timeout) — không có phản hồi HTTP. */
    public static final String NETWORK = "NETWORK";
    /** Backend trả phản hồi không đọc được theo hợp đồng envelope. */
    public static final String BAD_RESPONSE = "BAD_RESPONSE";

    public final T data;
    public final String code;
    public final String message;
    public final int triesLeft;
    /** Mã HTTP của phản hồi lỗi từ Backend; 0 nếu không có (mock, lỗi mạng). */
    public final int httpStatus;
    /** Lỗi theo từng trường (error.fieldErrors của Backend): field → thông điệp. Không bao giờ null. */
    public final Map<String, String> fieldErrors;
    /** {@code error.details} của Backend (M2 draft §0.1), vd {@code pinTriesLeft}. Không bao giờ null. */
    public final Map<String, Object> details;

    private Result(T data, String code, String message, int triesLeft) {
        this(data, code, message, triesLeft, 0, null, null);
    }

    private Result(T data, String code, String message, int triesLeft, int httpStatus, Map<String, String> fieldErrors,
                   Map<String, Object> details) {
        this.data = data; this.code = code; this.message = message; this.triesLeft = triesLeft;
        this.httpStatus = httpStatus;
        this.fieldErrors = fieldErrors == null ? Collections.<String, String>emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
        this.details = details == null ? Collections.<String, Object>emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }

    /** Lỗi do Backend thật trả về (HTTP status + error.code + fieldErrors). */
    public static <T> Result<T> httpFail(int httpStatus, String code, String message, Map<String, String> fieldErrors) {
        return new Result<>(null, code, message, -1, httpStatus, fieldErrors, null);
    }

    /** Như trên, kèm {@code error.details}; {@code triesLeft} lấy từ {@code details.pinTriesLeft} (-1 nếu không có). */
    public static <T> Result<T> httpFail(int httpStatus, String code, String message, Map<String, String> fieldErrors,
                                         int triesLeft, Map<String, Object> details) {
        return new Result<>(null, code, message, triesLeft, httpStatus, fieldErrors, details);
    }

    public static <T> Result<T> ok(T data) { return new Result<>(data, null, null, -1); }

    public static <T> Result<T> fail(String code, String message) { return new Result<>(null, code, message, -1); }

    public static <T> Result<T> fail(String code, String message, int triesLeft) {
        return new Result<>(null, code, message, triesLeft);
    }

    /** Lỗi nhưng vẫn mang dữ liệu (ví dụ giao dịch chờ đối soát). */
    public static <T> Result<T> failWith(T data, String code, String message) {
        return new Result<>(data, code, message, -1);
    }

    public boolean isOk() { return code == null; }
}
