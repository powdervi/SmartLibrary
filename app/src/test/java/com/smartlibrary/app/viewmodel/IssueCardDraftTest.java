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

/**
 * Kiểm tra trước phát hành — REST M2 v1.0 APPROVED §1.1, §6 (M2-D4/D5/D7) + Master Spec v1.1 §9.3.
 * Đồng hồ cố định 2026-12-03T17:30Z = 2026-12-04 00:30 giờ Việt Nam (UTC còn là hôm qua).
 */
public class IssueCardDraftTest {
    /** 2026-12-03T17:30:00Z. */
    static final long NOW = 1796319000000L;
    private IssueCardDraft d;

    static Reader student(String code, String name, String cls, String dob) {
        Reader r = new Reader();
        r.id = "2";
        r.studentCode = code;
        r.fullName = name;
        r.classDepartment = cls;
        r.dateOfBirth = dob;
        return r;
    }

    static CardSession session(String state) {
        return new CardSession("sid-1", "JAVACOS Virtual Contact Reader 0", "CONNECTED", null,
                new ChipStatus("0000000000000000", state, 3, 5, "2026-12-03T09:00:00Z", null, null));
    }

    @Before
    public void setUp() {
        d = new IssueCardDraft(() -> NOW);
        d.setStudent(student("DEV0001", "Sinh Vien Thu Nghiem", "CNTT-DEMO", "2004-05-06"));
        d.setSession(session(ChipStatus.BLANK));
        d.setExpiresOn("2028-12-31");
        d.setPin("1234".toCharArray());
        d.setPinConfirm("1234".toCharArray());
    }

    @Test
    public void clock_isAsiaHoChiMinh() {
        assertEquals("2026-12-04", d.today());
    }

    @Test
    public void valid_buildsCommand_withPinCopy() {
        assertTrue(d.problems().isEmpty());
        IssueCardDraft.Command c = d.build();
        assertNotNull(c);
        assertEquals(2L, c.studentId);
        assertEquals("sid-1", c.sessionId);
        assertEquals("2028-12-31", c.expiresOn);
        assertEquals("1234", new String(c.pin()));
        c.wipe();
        assertNull(c.pin());
        assertFalse(c.toString().contains("1234"));
    }

    @Test
    public void nonNumericStudentId_noCommand() {
        Reader r = student("DEV0001", "A", null, "2004-05-06");
        r.id = "abc";
        d.setStudent(r);
        assertNull(d.build());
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
    public void studentCode_printableAscii_1to12() {
        d.setStudent(student("ABCDEFGHIJKLM", "A", null, "2004-05-06"));
        assertTrue(d.problems().contains(Problem.STUDENT_CODE_INVALID));
        d.setStudent(student("SVĐ001", "A", null, "2004-05-06"));
        assertTrue(d.problems().contains(Problem.STUDENT_CODE_INVALID));
        d.setStudent(student("SV 001", "A", null, "2004-05-06")); // khoảng trắng 0x20 không hợp lệ (0x21–0x7E)
        assertTrue(d.problems().contains(Problem.STUDENT_CODE_INVALID));
        d.setStudent(student("ABCDEFGHIJKL", "A", null, "2004-05-06"));
        assertTrue(d.problems().isEmpty());
    }

    @Test
    public void utf8Bytes_blockWithoutTruncation() {
        String exact = "ỆỆỆỆỆỆỆỆỆỆỆỆỆỆỆỆ"; // 16 × 3 byte = 48
        assertEquals(48, IssueCardDraft.utf8Bytes(exact));
        d.setStudent(student("DEV0001", exact, "Khoa CNTT", "2004-05-06"));
        assertTrue(d.problems().isEmpty());
        d.setStudent(student("DEV0001", exact + "A", "Khoa Công nghệ thông tin và Truyền thông", "2004-05-06"));
        assertTrue(d.problems().contains(Problem.FULL_NAME_TOO_LONG));
        assertTrue(d.problems().contains(Problem.CLASS_DEPARTMENT_TOO_LONG));
        assertNull(d.build());
        // không cắt: hồ sơ giữ nguyên
        assertEquals(exact + "A", d.student().fullName);
    }

    @Test
    public void utf8Bytes_measuredAfterNfc() {
        String nfd = "Ệ"; // Ệ dạng tách (NFD): 5 byte UTF-8, NFC = 3 byte
        assertEquals(3, IssueCardDraft.utf8Bytes(nfd));
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 16; i++) s.append(nfd); // NFD 80 byte nhưng NFC 48 → hợp lệ
        d.setStudent(student("DEV0001", s.toString(), null, "2004-05-06"));
        assertTrue(d.problems().isEmpty());
    }

    @Test
    public void nulCharacter_rejected() {
        d.setStudent(student("DEV0001", "A\u0000B", "C\u0000", "2004-05-06"));
        assertTrue(d.problems().contains(Problem.FULL_NAME_INVALID));
        assertTrue(d.problems().contains(Problem.CLASS_DEPARTMENT_INVALID));
    }

    @Test
    public void classDepartment_optional_nameRequired() {
        d.setStudent(student("DEV0001", "Ten", null, "2004-05-06"));
        assertTrue(d.problems().isEmpty());
        d.setStudent(student("DEV0001", "  ", null, "2004-05-06"));
        assertTrue(d.problems().contains(Problem.FULL_NAME_INVALID));
    }

    @Test
    public void dob_required_validRange() {
        d.setStudent(student("DEV0001", "A", null, null));
        assertTrue(d.problems().contains(Problem.DOB_MISSING));
        d.setStudent(student("DEV0001", "A", null, "2004-02-30"));
        assertTrue(d.problems().contains(Problem.DOB_INVALID));
        d.setStudent(student("DEV0001", "A", null, "1899-12-31"));
        assertTrue(d.problems().contains(Problem.DOB_INVALID));
        d.setStudent(student("DEV0001", "A", null, "1900-01-01"));
        assertTrue(d.problems().isEmpty());
        d.setStudent(student("DEV0001", "A", null, "2026-12-04")); // hôm nay ICT: hợp lệ
        assertTrue(d.problems().isEmpty());
        d.setStudent(student("DEV0001", "A", null, "2026-12-05"));
        assertTrue(d.problems().contains(Problem.DOB_INVALID));
        d.setStudent(student("DEV0001", "A", null, "04/05/2004"));
        assertTrue(d.problems().contains(Problem.DOB_INVALID));
    }

    @Test
    public void expiresOn_afterTodayIct_max10Years() {
        assertFalse(d.isValidExpiry("2026-12-04")); // hôm nay ICT (UTC vẫn 12-03) → từ chối như Backend
        assertTrue(d.isValidExpiry("2026-12-05"));
        assertTrue(d.isValidExpiry("2036-12-04"));  // đúng +10 năm
        assertFalse(d.isValidExpiry("2036-12-05"));
        assertFalse(d.isValidExpiry("2030-13-01"));
        assertFalse(d.isValidExpiry(null));
        d.setExpiresOn("2036-12-05");
        assertTrue(d.problems().contains(Problem.EXPIRY_INVALID));
        assertNull(d.build());
    }

    @Test
    public void validityYears_fromTodayIct() {
        d.setValidityYears(4);
        assertEquals("2030-12-04", d.expiresOn());
        assertTrue(d.problems().isEmpty());
        assertEquals("2029-02-28", IssueCardDraft.plusYears("2028-02-29", 1));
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
