package com.smartlibrary.app.network.dto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import okio.Buffer;

/** Unit test body POST /api/v1/users: JSON đúng, escape đúng, role cố định STUDENT, không lộ mật khẩu. */
public class StudentAccountBodyTest {
    private static JsonObject parse(StudentAccountBody b) throws Exception {
        Buffer buf = new Buffer();
        b.writeTo(buf);
        return JsonParser.parseString(buf.readUtf8()).getAsJsonObject();
    }

    @Test
    public void json_hasExactlyFourFields_roleStudent() throws Exception {
        JsonObject o = parse(new StudentAccountBody("m2acc01", "abcd1234".toCharArray(), 7L));
        assertEquals(4, o.size());
        assertEquals("m2acc01", o.get("username").getAsString());
        assertEquals("abcd1234", o.get("password").getAsString());
        assertEquals("STUDENT", o.get("role").getAsString());
        assertEquals(7L, o.get("studentId").getAsLong());
    }

    @Test
    public void escapesQuotesBackslashControlAndUnicode() throws Exception {
        String pw = "a\"b\\c\nd\u0001éĐ😀";
        JsonObject o = parse(new StudentAccountBody("u.ser_1-x", pw.toCharArray(), 1L));
        assertEquals(pw, o.get("password").getAsString());
        assertEquals("u.ser_1-x", o.get("username").getAsString());
    }

    @Test
    public void injectionInPassword_cannotChangeRole() throws Exception {
        String pw = "x\",\"role\":\"ADMIN";
        StudentAccountBody b = new StudentAccountBody("victim", pw.toCharArray(), 1L);
        JsonObject o = parse(b);
        assertEquals("STUDENT", o.get("role").getAsString());
        assertEquals(pw, o.get("password").getAsString());
    }

    @Test
    public void callerArrayUntouched_bodyWipeable_redacted_oneShot() throws Exception {
        char[] pw = "secret-pass".toCharArray();
        StudentAccountBody b = new StudentAccountBody("abc", pw, 1L);
        assertEquals("secret-pass", new String(pw)); // repository chịu trách nhiệm ghi đè
        assertTrue(b.isOneShot());
        assertFalse(b.toString().contains("secret"));
        assertTrue(b.debugJsonForTest().contains("secret-pass"));
        b.wipe();
        assertFalse(b.debugJsonForTest().contains("secret"));
    }
}
