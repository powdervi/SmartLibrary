package com.smartlibrary.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.SmartCard;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Kiểm thử luật nghiệp vụ thư viện. */
public class LibraryRulesTest {
    private static final long D = LibraryRules.DAY;

    @Test public void pinRules() {
        assertTrue(LibraryRules.isValidPin("1234"));
        assertTrue(LibraryRules.isValidPin("123456"));
        assertFalse(LibraryRules.isValidPin("123"));
        assertFalse(LibraryRules.isValidPin("1234567"));
        assertFalse(LibraryRules.isValidPin("12a4"));
        assertTrue(LibraryRules.isValidPuk("12345678"));
        assertFalse(LibraryRules.isValidPuk("1234567"));
    }

    @Test public void overdueRoundsUp() {
        long due = 1_000_000L;
        assertEquals(0, LibraryRules.overdueDays(due, due));
        assertEquals(1, LibraryRules.overdueDays(due, due + 1));
        assertEquals(1, LibraryRules.overdueDays(due, due + D));
        assertEquals(7, LibraryRules.overdueDays(due, due + 6 * D + 10 * 3600_000L));
        assertEquals(14_000, LibraryRules.fineForDays(7));
    }

    @Test public void fineDeductsBalanceFirst() {
        long[] s = LibraryRules.settleFine(14_000, 10_000);
        assertEquals(10_000, s[0]);
        assertEquals(4_000, s[1]);
        s = LibraryRules.settleFine(4_000, 186_000);
        assertEquals(4_000, s[0]);
        assertEquals(0, s[1]);
    }

    private SmartCard card(long debt) {
        SmartCard c = new SmartCard();
        c.status = CardStatus.ACTIVE; c.debt = debt; c.pinTriesLeft = 3;
        c.expiresAt = System.currentTimeMillis() + 100 * D;
        return c;
    }

    private Loan loan(long due) {
        Loan l = new Loan();
        l.borrowedAt = due - 14 * D; l.dueAt = due;
        return l;
    }

    @Test public void debtThreshold() {
        List<Loan> none = new ArrayList<>();
        long now = System.currentTimeMillis();
        assertTrue(LibraryRules.checkBorrow(card(50_000), none, now).eligible());
        assertFalse(LibraryRules.checkBorrow(card(50_001), none, now).eligible());
    }

    @Test public void loanLimitAndOverdue() {
        long now = System.currentTimeMillis();
        List<Loan> five = new ArrayList<>();
        for (int i = 0; i < 5; i++) five.add(loan(now + 5 * D));
        assertFalse(LibraryRules.checkBorrow(card(0), five, now).eligible());
        List<Loan> overdue = new ArrayList<>();
        overdue.add(loan(now - D));
        assertFalse(LibraryRules.checkBorrow(card(0), overdue, now).eligible());
        SmartCard revoked = card(0);
        revoked.status = CardStatus.REVOKED;
        assertFalse(LibraryRules.checkBorrow(revoked, new ArrayList<>(), now).eligible());
        SmartCard expired = card(0);
        expired.expiresAt = now - D;
        assertFalse(LibraryRules.checkBorrow(expired, new ArrayList<>(), now).eligible());
    }

    @Test public void walletRules() {
        assertNull(LibraryRules.validateTopUp(0, 200_000));
        assertNotNull(LibraryRules.validateTopUp(4_900_000, 200_000));
        assertNull(LibraryRules.validateTopUp(4_800_000, 200_000));
        assertNotNull(LibraryRules.validateFinePayment(1_000, 4_000, 2_000));
        assertNotNull(LibraryRules.validateFinePayment(10_000, 4_000, 5_000));
        assertNull(LibraryRules.validateFinePayment(10_000, 4_000, 4_000));
    }
}
