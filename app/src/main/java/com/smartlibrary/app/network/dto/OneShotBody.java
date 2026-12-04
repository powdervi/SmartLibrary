package com.smartlibrary.app.network.dto;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * Body cho các lệnh GHI chip M3 (UNBLOCK, SET_INFO, SET_PHOTO). {@link #isOneShot()} = true → OkHttp không tự gửi lại
 * khi lỗi kết nối (không retry lệnh ghi mù). {@link #wipe()} ghi đè byte sau khi có phản hồi. {@link #toString()} không
 * in nội dung. PUK/PIN dựng trực tiếp từ {@code char[]} thành byte, không qua {@code String}.
 */
public final class OneShotBody extends RequestBody {
    public static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    public static final MediaType JPEG = MediaType.parse("image/jpeg");

    private final MediaType type;
    private final byte[] bytes;

    private OneShotBody(MediaType type, byte[] bytes) {
        this.type = type;
        this.bytes = bytes;
    }

    /** PUK đúng 8 chữ số ASCII (Master Spec §3.2). */
    public static boolean isPuk(@Nullable char[] p) { return digits(p, 8, 8); }

    /** PIN 4–6 chữ số ASCII. */
    public static boolean isPin(@Nullable char[] p) { return digits(p, 4, 6); }

    private static boolean digits(@Nullable char[] p, int min, int max) {
        if (p == null || p.length < min || p.length > max) return false;
        for (char c : p) if (c < '0' || c > '9') return false;
        return true;
    }

    /** {@code {"puk":"…","newPin":"…"}} — Contract M3 §2 {@code POST /card-sessions/{id}/unblock}. Không ghi đè mảng gọi vào. */
    public static OneShotBody unblock(@NonNull char[] puk, @NonNull char[] newPin) {
        if (!isPuk(puk)) throw new IllegalArgumentException("puk");
        if (!isPin(newPin)) throw new IllegalArgumentException("newPin");
        byte[] a = "{\"puk\":\"".getBytes(StandardCharsets.US_ASCII);
        byte[] m = "\",\"newPin\":\"".getBytes(StandardCharsets.US_ASCII);
        byte[] z = "\"}".getBytes(StandardCharsets.US_ASCII);
        byte[] out = new byte[a.length + puk.length + m.length + newPin.length + z.length];
        int i = 0;
        System.arraycopy(a, 0, out, i, a.length); i += a.length;
        for (char c : puk) out[i++] = (byte) c;
        System.arraycopy(m, 0, out, i, m.length); i += m.length;
        for (char c : newPin) out[i++] = (byte) c;
        System.arraycopy(z, 0, out, i, z.length);
        return new OneShotBody(JSON, out);
    }

    /**
     * {@code {"fullName":…,"dateOfBirth":"yyyy-MM-dd","classDepartment":…}} (NFC) — Contract M3 §3
     * {@code PATCH /card-sessions/{id}/profile}. Lưu ý: request dùng {@code dateOfBirth}, phản hồi hồ sơ dùng {@code birthDate}.
     */
    public static OneShotBody profile(@NonNull String fullName, @NonNull String birthDate, @NonNull String classDepartment) {
        String json = "{\"fullName\":" + quote(nfc(fullName)) + ",\"dateOfBirth\":" + quote(birthDate)
                + ",\"classDepartment\":" + quote(nfc(classDepartment)) + "}";
        return new OneShotBody(JSON, json.getBytes(StandardCharsets.UTF_8));
    }

    /** Ảnh JPEG thô ({@code Content-Type: image/jpeg}) — Contract M3 §4 {@code PUT /card-sessions/{id}/photo}. */
    public static OneShotBody jpeg(@NonNull byte[] jpeg) { return new OneShotBody(JPEG, jpeg.clone()); }

    public static String nfc(String s) { return Normalizer.normalize(s, Normalizer.Form.NFC); }

    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    @Nullable @Override public MediaType contentType() { return type; }

    @Override public long contentLength() { return bytes.length; }

    @Override public boolean isOneShot() { return true; }

    @Override public void writeTo(@NonNull BufferedSink sink) throws java.io.IOException { sink.write(bytes); }

    public void wipe() { Arrays.fill(bytes, (byte) 0); }

    /** Chỉ cho test. */
    String debugTextForTest() { return new String(bytes, StandardCharsets.UTF_8); }

    @NonNull @Override public String toString() { return "OneShotBody[" + type + ", REDACTED]"; }
}
