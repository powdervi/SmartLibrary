package com.smartlibrary.app.network;

public final class ApiConfig {
    /** true = dùng Mock Repository (Chế độ Demo). */
    public static final boolean USE_MOCK = true;
    /** Địa chỉ Backend Spring Boot (10.0.2.2 = máy host khi chạy emulator). */
    public static final String BASE_URL = "http://10.0.2.2:8080/";

    private ApiConfig() {}
}
