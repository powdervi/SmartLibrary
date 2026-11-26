package com.smartlibrary.app.model;

import java.util.ArrayList;
import java.util.List;

/** Kết quả kiểm tra điều kiện mượn sách. */
public class Eligibility {
    public static class Check {
        public final String label;
        public final String value;
        public final boolean passed;

        public Check(String label, String value, boolean passed) {
            this.label = label; this.value = value; this.passed = passed;
        }
    }

    public final List<Check> checks = new ArrayList<>();

    public boolean eligible() {
        for (Check c : checks) if (!c.passed) return false;
        return true;
    }

    public String firstFailure() {
        for (Check c : checks) if (!c.passed) return c.label + ": " + c.value;
        return null;
    }
}
