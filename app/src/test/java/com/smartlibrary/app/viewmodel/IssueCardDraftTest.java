package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.OneTimeSecret;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.viewmodel.IssueCardDraft.Problem;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Kiểm tra trước phát hành thẻ theo Master Spec §9.3 + Profile 100B (Phụ lục A §3.2). */
public class IssueCardDraftTest {
    private IssueCardDraft d;

    private static Reader student(String code, String name, String cls) {
        Reader r = new Reader();
        r.id = "2";
        r.studentCode = code;
        r.fullName = name;
        r.classDepartment = cls;
        r.dateOfBirth = "2004-05-06";
        return r;
    }

    private static CardSession session(String state) {
        return new CardSession("sid-1", "JAVACOS Virtual Contact Reader 0", "CONNECTED", null,
                new ChipStatus("0000000000000000", state, 3, 5, "2026-12-03T09:00:00Z", null, null));
    }

    @Before
    public void setUp() {
        d = new IssueCardDraft();
        d.setStudent(student("DEV0001", "Sinh Vien Thu Nghiem", "CNTT-DEMO"));
        d.setSession(session(ChipStatus.BLANK));
        d.setExpiresOn("2028-12-31");
        d.setPin("1234".toCharArray());
        d.setPinConfirm("1234".toCharArray());
    }

    @Test
    public void valid_buildsCommand_withPinCopy() {
        assertTrue(d.problems().isEmpty());
        IssueCardDraft.Command c = d.build();
        assertNotNull(c);
        assertEquals("2", c.studentId);
        assertEquals("sid-1", c.sessionId);
        assertEquals("2028-12-31", c.expiresOn);
        assertEquals("1234", new String(c.pin()));
        c.wipe();
        assertNull(c.pin());
        assertFalse(c.toString().contains("1234"));
    }

    @Test
    public void cardNotBlank_blocked() {
        d.setSession(session(ChipStatus.ACTIVE));
        assertEquals(Collections.singletonList(Problem.CARD_NOT_BLANK), d.problems());
        assertNull(d.build());
    }

    @Test
    public void noSession_blocked() {
        d.setSession(null);
        assertTrue(d.problems().contains(Problem.NO_SESSION));
    }

    @Test
    public void pinRules() {
        d.setPin("12".toCharArray());
        assertTrue(d.problems().contains(Problem.PIN_INVALID));
        d.setPin("1234567".toCharArray());
        assertTrue(d.problems().contains(Problem.PIN_INVALID));
        d.setPin("12a4".toCharArray());
        assertTrue(d.problems().contains(Problem.PIN_INVALID));
        d.setPin("123456".toCharArray());
        assertTrue(d.problems().contains(Problem.PIN_MISMATCH));
        d.setPinConfirm("123456".toCharArray());
        assertTrue(d.problems().isEmpty());
    }

    @Test
    public void clearPin_removesPin() {
        d.clearPin();
        assertFalse(d.hasPin());
        assertTrue(d.problems().contains(Problem.PIN_MISSING));
        assertFalse(d.toString().contains("1234"));
    }

    @Test
    public void setPin_storesCopy_callerCanWipe() {
        char[] in = "4321".toCharArray();
        d.setPin(in);
        d.setPinConfirm("4321".toCharArray());
        Arrays.fill(in, '\0');
        assertEquals("4321", new String(d.build().pin()));
    }

    @Test
    public void studentCode_mustBeAsciiMax12() {
        d.setStudent(student("ABCDEFGHIJKLM", "A", "B"));
        assertTrue(d.problems().contains(Problem.STUDENT_CODE_INVALID));
        d.setStudent(student("SVĐ001", "A", "B"));
        assertTrue(d.problems().contains(Problem.STUDENT_CODE_INVALID));
        d.setStudent(student("ABCDEFGHIJKL", "A", "B"));
        assertTrue(d.problems().isEmpty());
    }

    @Test
    public void byteLength_warnings_utf8() {
        // 16 ký tự tiếng Việt có dấu × 3 byte = 48 byte → vừa đủ, không cảnh báo
        String exact = "ỆỆỆỆỆỆỆỆỆỆỆỆỆỆỆỆ";
        assertEquals(48, IssueCardDraft.utf8Bytes(exact));
        d.setStudent(student("DEV0001", exact, "CNTT"));
        assertTrue(d.warnings().isEmpty());
        d.setStudent(student("DEV0001", exact + "A", "Khoa Công nghệ thông tin và Truyền thông"));
        assertEquals(2, d.warnings().size());
        assertTrue(d.problems().isEmpty()); // cảnh báo, không chặn (Backend cắt theo byte)
    }

    @Test
    public void oneTimeSecret_revealUntilWiped_redactedToString() {
        OneTimeSecret s = new OneTimeSecret("12345678".toCharArray());
        assertEquals("12345678", s.reveal());
        assertFalse(s.toString().contains("1234"));
        s.wipe();
        assertTrue(s.isWiped());
        assertNull(s.reveal());
    }
}
