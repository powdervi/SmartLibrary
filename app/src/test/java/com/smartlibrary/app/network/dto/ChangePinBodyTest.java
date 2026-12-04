package com.smartlibrary.app.network.dto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import okio.Buffer;

/** Unit test body change-pin: JSON đúng hợp đồng M3-PIN-B1, chỉ nhận 4–6 chữ số ASCII, one-shot, xoá được, không lộ PIN. */
public class ChangePinBodyTest {
    @Test
    public void json_exactContract() throws Exception {
        ChangePinBody b = new ChangePinBody("1357".toCharArray(), "864209".toCharArray());
        Buffer buf = new Buffer();
        b.writeTo(buf);
        assertEquals("{\"oldPin\":\"1357\",\"newPin\":\"864209\"}", buf.readUtf8());
        assertEquals(b.contentLength(), "{\"oldPin\":\"1357\",\"newPin\":\"864209\"}".length());
        assertTrue(b.contentType().toString().startsWith("application/json"));
    }

    @Test
    public void rejectsNonPin() {
        String[] bad = {"", "123", "1234567", "12a4", "12 4", "１２３４", "-123"};
        for (String s : bad) {
            try {
                new ChangePinBody(s.toCharArray(), "5678".toCharArray());
                fail("phải từ chối " + s);
            } catch (IllegalArgumentException expected) { }
            try {
                new ChangePinBody("5678".toCharArray(), s.toCharArray());
                fail("phải từ chối " + s);
            } catch (IllegalArgumentException expected) { }
        }
    }

    @Test
    public void oneShot_wipe_redacted_callerUntouched() {
        char[] o = "1357".toCharArray(), n = "8642".toCharArray();
        ChangePinBody b = new ChangePinBody(o, n);
        assertEquals("1357", new String(o)); // repository chịu trách nhiệm ghi đè
        assertTrue(b.isOneShot());
        assertFalse(b.toString().contains("1357"));
        assertFalse(b.toString().contains("8642"));
        b.wipe();
        assertFalse(b.debugJsonForTest().contains("1357"));
        assertFalse(b.debugJsonForTest().contains("8642"));
    }
}
