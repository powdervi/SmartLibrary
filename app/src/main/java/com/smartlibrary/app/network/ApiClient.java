package com.smartlibrary.app.network;

import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Tạo Retrofit/OkHttp tới Backend Spring Boot. Không gắn HttpLoggingInterceptor:
 * header Authorization và body chứa dữ liệu cá nhân không được ghi log.
 */
public final class ApiClient {
    private static ApiService service;

    private ApiClient() {}

    public static synchronized ApiService service() {
        if (service == null) service = create(ApiConfig.baseUrl(), CredentialStore.app());
        return service;
    }

    /** Dùng trực tiếp trong test (MockWebServer) với base URL và kho credentials riêng. */
    public static ApiService create(String baseUrl, CredentialStore store) {
        HttpUrl url = HttpUrl.get(baseUrl);
        OkHttpClient http = new OkHttpClient.Builder()
                .addInterceptor(new BasicAuthInterceptor(url, store))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build();
        return new Retrofit.Builder()
                .baseUrl(url)
                .client(http)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(ApiService.class);
    }
}
