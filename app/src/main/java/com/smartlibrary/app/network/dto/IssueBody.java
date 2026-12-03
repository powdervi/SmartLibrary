package com.smartlibrary.app.network.dto;

import androidx.annotation.NonNull;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * Body {@code POST /api/v1/cards/issue} — REST M2 v1.0 APPROVED §1.1 (Backend {@code IssueCardRequest}):
 * {@code {"idempotencyKey","sessionId","studentId","pin","puk","expiresOn"}}. Không có CardID/policy (Backend quản lý).
 * <ul>
 *   <li>PIN/PUK chèn thẳng từ {@code char[]} (chỉ chữ số → không cần escape), không qua {@code String}/Gson;
 *   trường không bí mật được escape bằng Gson.</li>
 *   <li>{@link #wipe()} khi request kết thúc; {@link #isOneShot()} = true → OkHttp không tự gửi lại ngầm.</li>
 *   <li>Không có {@code toString()} lộ nội dung.</li>
 * </ul>
 */
public final class IssueBody extends RequestBody {
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final Gson GSON = new Gson();

    private final byte[] bytes;

    public IssueBody(@NonNull String idempotencyKey, @NonNull String sessionId, long studentId,
                     @NonNull char[] pin, @NonNull char[] puk, @NonNull String expiresOn) {
        requireDigits(pin, 4, 6, "pin");
        requireDigits(puk, 8, 8, "puk");
        byte[] head = utf8("{\"idempotencyKey\":" + GSON.toJson(idempotencyKey)
                + ",\"sessionId\":" + GSON.toJson(sessionId)
                + ",\"studentId\":" + studentId
                + ",\"pin\":\"");
        byte[] mid = utf8("\",\"puk\":\"");
        byte[] tail = utf8("\",\"expiresOn\":" + GSON.toJson(expiresOn) + "}");
        // Ghép thẳng vào một mảng đúng kích thước (không bộ đệm trung gian chứa PIN/PUK).
        bytes = new byte[head.length + pin.length + mid.length + puk.length + tail.length];
        int o = 0;
        System.arraycopy(head, 0, bytes, o, head.length); o += head.length;
        for (char c : pin) bytes[o++] = (byte) c;
        System.arraycopy(mid, 0, bytes, o, mid.length); o += mid.length;
        for (char c : puk) bytes[o++] = (byte) c;
        System.arraycopy(tail, 0, bytes, o, tail.length);
    }

    private static void requireDigits(char[] v, int min, int max, String field) {
        if (v.length < min || v.length > max) throw new IllegalArgumentException(field + " length");
        for (char c : v) if (c < '0' || c > '9') throw new IllegalArgumentException(field + " digits");
    }

    private static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    @Override
    public MediaType contentType() { return JSON; }

    @Override
    public long contentLength() { return bytes.length; }

    @Override
    public void writeTo(@NonNull BufferedSink sink) throws IOException { sink.write(bytes); }

    /** Không retry ngầm: ISSUE_CARD là lệnh ghi; gửi lại chỉ khi người dùng bấm, với cùng key + cùng body. */
    @Override
    public boolean isOneShot() { return true; }

    public void wipe() { Arrays.fill(bytes, (byte) 0); }

    @Override
    public String toString() { return "IssueBody[REDACTED]"; }
}
