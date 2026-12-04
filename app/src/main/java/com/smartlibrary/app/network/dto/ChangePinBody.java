package com.smartlibrary.app.network.dto;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * Body {@code {"oldPin":"…","newPin":"…"}} cho {@code POST /card-sessions/{id}/change-pin} (M3-PIN-B1, Backend
 * {@code ChangePinRequest(char[] oldPin, char[] newPin)}).
 * <ul>
 *   <li>Dựng thẳng từ {@code char[]} (không qua {@code String}/Gson) để ghi đè được; {@link #wipe()} khi request kết thúc.</li>
 *   <li>Chỉ nhận 4–6 chữ số ASCII (không cần escape JSON) — sai định dạng ném {@link IllegalArgumentException}.</li>
 *   <li>{@link #isOneShot()} = true: OkHttp KHÔNG tự gửi lại (mỗi lần gửi có thể trừ một lượt PIN trên chip).</li>
 *   <li>Không có {@code toString()} lộ nội dung.</li>
 * </ul>
 */
public final class ChangePinBody extends RequestBody {
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final byte[] P1 = "{\"oldPin\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] P2 = "\",\"newPin\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] P3 = "\"}".getBytes(StandardCharsets.US_ASCII);

    private final byte[] bytes;

    /** Sao chép hai PIN vào bộ đệm riêng; KHÔNG xoá mảng của người gọi. */
    public ChangePinBody(@NonNull char[] oldPin, @NonNull char[] newPin) {
        if (!isPin(oldPin) || !isPin(newPin)) throw new IllegalArgumentException("PIN must be 4-6 ASCII digits");
        bytes = new byte[P1.length + oldPin.length + P2.length + newPin.length + P3.length];
        int at = put(P1, 0);
        for (char c : oldPin) bytes[at++] = (byte) c;
        at = put(P2, at);
        for (char c : newPin) bytes[at++] = (byte) c;
        put(P3, at);
    }

    private int put(byte[] src, int at) {
        System.arraycopy(src, 0, bytes, at, src.length);
        return at + src.length;
    }

    /** 4–6 chữ số ASCII '0'–'9'. */
    public static boolean isPin(char[] pin) {
        if (pin == null || pin.length < 4 || pin.length > 6) return false;
        for (char c : pin) if (c < '0' || c > '9') return false;
        return true;
    }

    @Override
    public MediaType contentType() { return JSON; }

    @Override
    public long contentLength() { return bytes.length; }

    @Override
    public void writeTo(@NonNull BufferedSink sink) throws IOException { sink.write(bytes); }

    @Override
    public boolean isOneShot() { return true; }

    /** Ghi đè cả hai PIN trong bộ đệm. */
    public void wipe() { Arrays.fill(bytes, (byte) 0); }

    /** Chỉ cho test. */
    String debugJsonForTest() { return new String(bytes, StandardCharsets.US_ASCII); }

    @Override
    public String toString() { return "ChangePinBody[REDACTED]"; }
}
