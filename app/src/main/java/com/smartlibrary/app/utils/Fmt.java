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

    /** 3072 → "3.072 B". */
    public static String bytes(long n) { return String.format(VI, "%,d B", n).replace(',', '.'); }

    public static String date(long t) { return t <= 0 ? "—" : new SimpleDateFormat("dd/MM/yyyy", VI).format(new Date(t)); }

    /** ISO yyyy-MM-dd (Backend) → dd/MM/yyyy; null/sai định dạng → "—". */
    public static String isoDate(String iso) {
        if (iso == null || !iso.matches("\\d{4}-\\d{2}-\\d{2}")) return "—";
        return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
    }

    /** dd/MM/yyyy (người dùng nhập) → ISO yyyy-MM-dd; null nếu không phải ngày hợp lệ. */
    public static String vnDateToIso(String vn) {
        if (vn == null || !vn.trim().matches("\\d{1,2}/\\d{1,2}/\\d{4}")) return null;
        SimpleDateFormat in = new SimpleDateFormat("d/M/yyyy", VI);
        in.setLenient(false);
        try {
            Date d = in.parse(vn.trim());
            return d == null ? null : new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d);
        } catch (java.text.ParseException e) {
            return null;
        }
    }

    /** ISO-8601 Instant UTC (Backend, ví dụ 2026-12-02T09:02:17.753Z) → giờ máy dd/MM/yyyy HH:mm. */
    public static String isoInstant(String iso) {
        if (iso == null || iso.length() < 19) return "—";
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        in.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        try {
            Date d = in.parse(iso.substring(0, 19));
            return d == null ? "—" : time(d.getTime());
        } catch (java.text.ParseException e) {
            return "—";
        }
    }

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
