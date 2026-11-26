package com.smartlibrary.app.network;

/** Khuôn phản hồi JSON chuẩn của Backend: { success, data, code, message }. */
public class ApiEnvelope<T> {
    public boolean success;
    public T data;
    public String code;
    public String message;
}
