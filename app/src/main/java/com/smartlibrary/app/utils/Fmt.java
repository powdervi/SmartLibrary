package com.smartlibrary.app.utils;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Định dạng hiển thị tiếng Việt. */
public final class Fmt {
    private static final Locale VI = new Locale("vi", "VN");

    private Fmt() {}

    /** 186000 → "186.000đ" */
    public static String money(long v) {
        String s = String.format(Locale.US, "%,d", Math.abs(v)).replace(',', '.');
        return (v < 0 ? "−" : "") + s + "đ";
    }

    public static String signedMoney(long v) {
        if (v == 0) return "0đ";
        return (v > 0 ? "+" : "") + money(v);
    }

    public static String date(long t) { return t <= 0 ? "—" : new SimpleDateFormat("dd/MM/yyyy", VI).format(new Date(t)); }

    public static String shortDate(long t) { return new SimpleDateFormat("dd/MM", VI).format(new Date(t)); }

    public static String time(long t) { return new SimpleDateFormat("dd/MM/yyyy HH:mm", VI).format(new Date(t)); }

    public static String clock(long t) { return new SimpleDateFormat("HH:mm", VI).format(new Date(t)); }

    public static String weekday(long t) {
        String s = new SimpleDateFormat("EEEE, dd/MM/yyyy", VI).format(new Date(t));
        return s.substring(0, 1).toUpperCase(VI) + s.substring(1);
    }

    public static String counter(int c) { return String.format(Locale.US, "%04d", Math.max(c, 0)); }

    /** "6 ngày 10 giờ 32 phút" */
    public static String duration(long ms) {
        long m = ms / 60000;
        long d = m / (60 * 24), h = (m / 60) % 24, mm = m % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append(" ngày ");
        if (h > 0) sb.append(h).append(" giờ ");
        sb.append(mm).append(" phút");
        return sb.toString();
    }

    /** Bỏ dấu + chữ thường để tìm kiếm tiếng Việt. */
    public static String fold(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    /** Chỉ lấy chữ số từ chuỗi người dùng nhập. */
    public static long parseAmount(String s) {
        if (s == null) return 0;
        String d = s.replaceAll("\\D", "");
        if (d.isEmpty()) return 0;
        try { return Long.parseLong(d); } catch (NumberFormatException e) { return Long.MAX_VALUE; }
    }

    public static String greeting(long t) {
        int h = Integer.parseInt(new SimpleDateFormat("H", VI).format(new Date(t)));
        if (h < 11) return "Chào buổi sáng";
        if (h < 14) return "Chào buổi trưa";
        if (h < 18) return "Chào buổi chiều";
        return "Chào buổi tối";
    }
}
