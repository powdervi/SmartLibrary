package com.smartlibrary.app.network.dto;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * Body {@code POST /api/v1/users} để cấp tài khoản STUDENT:
 * {@code {"username":"…","password":"…","role":"STUDENT","studentId":N}} (Backend {@code CreateUserRequest}).
 * <ul>
 *   <li>{@code role} cố định {@code STUDENT}: lớp này không thể tạo tài khoản ADMIN.</li>
 *   <li>Mật khẩu đi thẳng từ {@code char[]} vào bộ đệm byte (không qua {@code String}/Gson) để ghi đè được;
 *       {@link #wipe()} khi request kết thúc. Không có {@code toString()} lộ nội dung.</li>
 *   <li>{@link #isOneShot()} = true: OkHttp không tự gửi lại POST ghi này.</li>
 * </ul>
 */
public final class StudentAccountBody extends RequestBody {
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private final byte[] bytes;

    /** Sao chép username/mật khẩu vào bộ đệm riêng; KHÔNG xoá mảng của người gọi. */
    public StudentAccountBody(@NonNull String username, @NonNull char[] password, long studentId) {
        char[] json = null;
        try {
            StringBuilder head = new StringBuilder("{\"username\":\"");
            appendEscaped(head, username);
            head.append("\",\"password\":\"");
            String tail = "\",\"role\":\"STUDENT\",\"studentId\":" + studentId + "}";
            int pwLen = escapedLength(password);
            json = new char[head.length() + pwLen + tail.length()];
            head.getChars(0, head.length(), json, 0);
            writeEscaped(password, json, head.length());
            tail.getChars(0, tail.length(), json, head.length() + pwLen);
            ByteBuffer bb = StandardCharsets.UTF_8.encode(CharBuffer.wrap(json));
            bytes = new byte[bb.remaining()];
            bb.get(bytes);
            if (bb.hasArray()) Arrays.fill(bb.array(), (byte) 0);
        } finally {
            if (json != null) Arrays.fill(json, '\0');
        }
    }

    private static void appendEscaped(StringBuilder sb, String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char[] e = escape(c);
            if (e == null) sb.append(c); else sb.append(e);
        }
    }

    private static int escapedLength(char[] s) {
        int n = 0;
        for (char c : s) { char[] e = escape(c); n += e == null ? 1 : e.length; }
        return n;
    }

    private static void writeEscaped(char[] s, char[] out, int at) {
        for (char c : s) {
            char[] e = escape(c);
            if (e == null) out[at++] = c;
            else { System.arraycopy(e, 0, out, at, e.length); at += e.length; }
        }
    }

    /** JSON string escape (RFC 8259): {@code "} {@code \} và ký tự điều khiển; null = giữ nguyên. */
    private static char[] escape(char c) {
        if (c == '"' || c == '\\') return new char[]{'\\', c};
        if (c < 0x20) {
            String hex = Integer.toHexString(c);
            return ("\\u" + "0000".substring(hex.length()) + hex).toCharArray();
        }
        return null;
    }

    @Override
    public MediaType contentType() { return JSON; }

    @Override
    public long contentLength() { return bytes.length; }

    @Override
    public void writeTo(@NonNull BufferedSink sink) throws IOException { sink.write(bytes); }

    /** POST tạo tài khoản không idempotent: không để OkHttp gửi lại ngầm. */
    @Override
    public boolean isOneShot() { return true; }

    /** Ghi đè bộ đệm (chứa mật khẩu). */
    public void wipe() { Arrays.fill(bytes, (byte) 0); }

    /** Chỉ cho test: nội dung JSON hiện tại. */
    String debugJsonForTest() {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public String toString() { return "StudentAccountBody[REDACTED]"; }
}
