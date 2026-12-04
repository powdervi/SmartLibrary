package com.smartlibrary.app.network.dto;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import okio.Buffer;

/** M3: body one-shot của UNBLOCK / SET_INFO / SET_PHOTO. Giá trị PUK/PIN là giả lập. */
public class OneShotBodyTest {
    private static String text(OneShotBody b) throws Exception {
        Buffer buf = new Buffer();
        b.writeTo(buf);
        return buf.readUtf8();
    }

    @Test
    public void unblock_exactJson_oneShot_redacted_wipe() throws Exception {
        OneShotBody b = OneShotBody.unblock("24681357".toCharArray(), "9753".toCharArray());
        assertEquals("{\"puk\":\"24681357\",\"newPin\":\"9753\"}", text(b));
        assertTrue(b.isOneShot());
        assertTrue(b.contentType().toString().startsWith("application/json"));
        assertFalse(b.toString().contains("24681357"));
        b.wipe();
        assertFalse(b.debugTextForTest().contains("2468"));
    }

    @Test
    public void unblock_rejectsBadPukOrPin() {
        String[][] bad = {{"1234567", "1234"}, {"123456789", "1234"}, {"1234567a", "1234"}, {"１２３４５６７８", "1234"},
                {"12345678", "123"}, {"12345678", "1234567"}, {"12345678", "12a4"}};
        for (String[] x : bad) {
            try {
                OneShotBody.unblock(x[0].toCharArray(), x[1].toCharArray());
                fail(x[0] + "/" + x[1]);
            } catch (IllegalArgumentException expected) { }
        }
    }

    @Test
    public void profile_jsonEscapedAndNfc() throws Exception {
        // "Nguyễn" dạng tổ hợp (NFD) → gửi dạng NFC
        String nfd = java.text.Normalizer.normalize("Nguyễn \"A\"", java.text.Normalizer.Form.NFD);
        OneShotBody b = OneShotBody.profile(nfd, "2004-05-06", "CNTT\\K65");
        assertEquals("{\"fullName\":\"Nguyễn \\\"A\\\"\",\"dateOfBirth\":\"2004-05-06\",\"classDepartment\":\"CNTT\\\\K65\"}", text(b));
        assertTrue(b.isOneShot());
    }

    @Test
    public void jpeg_rawBytes_imageJpeg_copy() throws Exception {
        byte[] j = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 2, (byte) 0xFF, (byte) 0xD9};
        OneShotBody b = OneShotBody.jpeg(j);
        assertEquals("image/jpeg", b.contentType().toString());
        Buffer buf = new Buffer();
        b.writeTo(buf);
        assertArrayEquals(j, buf.readByteArray());
        b.wipe();
        assertEquals((byte) 0xFF, j[0]); // bản của người gọi không bị đụng
    }
}
