package com.smartlibrary.app.model;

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

    public final T data;
    public final String code;
    public final String message;
    public final int triesLeft;

    private Result(T data, String code, String message, int triesLeft) {
        this.data = data; this.code = code; this.message = message; this.triesLeft = triesLeft;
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
