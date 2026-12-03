package com.smartlibrary.app.network.dto;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * Body {@code {"pin":"…"}} cho {@code POST /card-sessions/{id}/verify-pin} (M2 draft §3; Backend
 * {@code VerifyPinRequest(char[] pin)} nhận chuỗi JSON).
 * <p>Dựng trực tiếp từ {@code char[]} (không qua {@code String}/Gson) để có thể ghi đè sau khi gửi;
 * {@link #wipe()} gọi khi request kết thúc. PIN chỉ gồm 4–6 chữ số (đã kiểm ở UI) nên không cần escape JSON.
 * Không có {@code toString()} lộ nội dung.</p>
 */
public final class PinBody extends RequestBody {
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final byte[] PREFIX = "{\"pin\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SUFFIX = "\"}".getBytes(StandardCharsets.US_ASCII);

    private final byte[] bytes;

    /** Sao chép PIN (chỉ chữ số) vào bộ đệm riêng; KHÔNG xoá mảng của người gọi. */
    public PinBody(@NonNull char[] pin) {
        for (char c : pin) if (c < '0' || c > '9') throw new IllegalArgumentException("PIN must be digits");
        bytes = new byte[PREFIX.length + pin.length + SUFFIX.length];
        System.arraycopy(PREFIX, 0, bytes, 0, PREFIX.length);
        for (int i = 0; i < pin.length; i++) bytes[PREFIX.length + i] = (byte) pin[i];
        System.arraycopy(SUFFIX, 0, bytes, PREFIX.length + pin.length, SUFFIX.length);
    }

    @Override
    public MediaType contentType() { return JSON; }

    @Override
    public long contentLength() { return bytes.length; }

    @Override
    public void writeTo(@NonNull BufferedSink sink) throws IOException { sink.write(bytes); }

    /**
     * One-shot: OkHttp không tự gửi lại body này (retryOnConnectionFailure/redirect) sau khi đã bắt đầu gửi —
     * mỗi VERIFY_PIN tới thẻ trừ một lượt thử nên tuyệt đối không retry ngầm.
     */
    @Override
    public boolean isOneShot() { return true; }

    /** Ghi đè PIN trong bộ đệm. */
    public void wipe() { Arrays.fill(bytes, (byte) 0); }

    @Override
    public String toString() { return "PinBody[REDACTED]"; }
}
