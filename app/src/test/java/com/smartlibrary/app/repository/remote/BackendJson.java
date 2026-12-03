package com.smartlibrary.app.repository.remote;

import okhttp3.mockwebserver.MockResponse;

/** JSON lấy nguyên cấu trúc từ BACKEND_IMPLEMENTATION_REPORT.md (lần chạy thật của Backend). */
final class BackendJson {
    private BackendJson() {}

    static final String ADMIN_ME = "{\"data\":{\"id\":274,\"username\":\"demo-admin\",\"role\":\"ADMIN\",\"status\":\"ACTIVE\",\"studentId\":null}}";
    static final String STUDENT_ME = "{\"data\":{\"id\":275,\"username\":\"student001\",\"role\":\"STUDENT\",\"status\":\"ACTIVE\",\"studentId\":146}}";
    static final String STUDENT_146 = "{\"id\":146,\"studentCode\":\"B21DCCN001\",\"fullName\":\"Nguyen Van An\",\"dateOfBirth\":\"2003-04-05\","
            + "\"classDepartment\":\"D21CQAT01\",\"avatarUrl\":\"https://cdn.example.org/avatars/b21dccn001.png\",\"userId\":275,"
            + "\"createdAt\":\"2026-12-02T09:02:17.753Z\",\"updatedAt\":\"2026-12-02T09:02:19.493Z\"}";
    static final String STUDENT_147 = "{\"id\":147,\"studentCode\":\"B21DCCN002\",\"fullName\":\"Tran Thi Binh\",\"dateOfBirth\":null,"
            + "\"classDepartment\":null,\"avatarUrl\":null,\"userId\":null,"
            + "\"createdAt\":\"2026-12-02T09:03:00Z\",\"updatedAt\":\"2026-12-02T09:03:00Z\"}";

    static String error(String code, String message) {
        return "{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\",\"requestId\":\"105c2bb1-d051-43c8-b319-c7cfb8a1973e\"}}";
    }

    static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body);
    }

    static MockResponse unauthorized(String code, String message) {
        return json(401, error(code, message)).setHeader("WWW-Authenticate", "Basic realm=\"SmartLibrary\"");
    }
}
