package com.smartlibrary.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class FmtIsoTest {
    @Test
    public void isoDate_toVietnameseDisplay() {
        assertEquals("05/04/2003", Fmt.isoDate("2003-04-05"));
        assertEquals("—", Fmt.isoDate(null));
        assertEquals("—", Fmt.isoDate("05/04/2003"));
    }

    @Test
    public void vnDate_toIso_rejectsImpossibleDates() {
        assertEquals("2003-04-05", Fmt.vnDateToIso("5/4/2003"));
        assertEquals("2003-04-05", Fmt.vnDateToIso("05/04/2003"));
        assertNull(Fmt.vnDateToIso("31/02/2003"));
        assertNull(Fmt.vnDateToIso("2003-04-05"));
        assertNull(Fmt.vnDateToIso(""));
    }
}
