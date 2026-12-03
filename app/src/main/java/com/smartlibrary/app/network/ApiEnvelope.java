package com.smartlibrary.app.network;

import java.util.List;
import java.util.Map;

/**
 * Khuôn phản hồi JSON của Backend Spring Boot (khớp {@code common.api.ApiResponse}):
 * <ul>
 *   <li>Thành công: {@code {"data": ...}}; danh sách phân trang thêm {@code "page"}.</li>
 *   <li>Lỗi: {@code {"error": {"code", "message", "requestId", "fieldErrors"?}}}.</li>
 * </ul>
 * HTTP status luôn phản ánh kết quả; envelope không thay thế status.
 */
public class ApiEnvelope<T> {
    public T data;
    public PageMeta page;
    public ApiError error;

    /** {@code page} của danh sách phân trang. */
    public static class PageMeta {
        public int number;
        public int size;
        public long totalElements;
        public int totalPages;
    }

    /** {@code error}: code là định danh ổn định để Android rẽ nhánh; message dành cho người đọc. */
    public static class ApiError {
        public String code;
        public String message;
        public String requestId;
        public List<FieldViolation> fieldErrors;
        /** M2 draft §0.1: giá trị máy đọc (vd {@code pinTriesLeft}); không bao giờ chứa PIN/PUK. */
        public Map<String, Object> details;
    }

    public static class FieldViolation {
        public String field;
        public String message;
    }
}
