package com.smartlibrary.app.demo;

import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.Eligibility;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.utils.Fmt;

import java.util.List;

/** Luật nghiệp vụ thuần (không phụ thuộc Android) — dùng chung cho mock Backend và kiểm thử. */
public final class LibraryRules {
    public static final long DAY = 24L * 60 * 60 * 1000;
    public static final int MAX_PIN_TRIES = 3;
    public static final int MAX_PUK_TRIES = 5;
    public static final int MAX_LOANS = 5;
    public static final int LOAN_DAYS = 14;
    public static final long DEBT_LIMIT = 50_000;
    public static final long FINE_PER_DAY = 2_000;
    public static final long MAX_BALANCE = 5_000_000;
    public static final long MIN_TOP_UP = 10_000;
    public static final int MAX_CARD_HISTORY = 30;
    /** Giới hạn ảnh gốc ở mức giao diện demo. */
    public static final long MAX_SOURCE_PHOTO_BYTES = 2L * 1024 * 1024;
    /** Kích thước tối đa của ảnh JPEG ghi lên chip. */
    public static final int MAX_CARD_PHOTO_BYTES = 3072;

    private LibraryRules() {}

    public static boolean isValidPin(String pin) { return pin != null && pin.matches("\\d{4,6}"); }

    public static boolean isValidPuk(String puk) { return puk != null && puk.matches("\\d{8}"); }

    /** Số ngày quá hạn, làm tròn lên theo ngày. */
    public static int overdueDays(long dueAt, long returnAt) {
        if (returnAt <= dueAt) return 0;
        long diff = returnAt - dueAt;
        return (int) ((diff + DAY - 1) / DAY);
    }

    public static long fineForDays(int days) { return days * FINE_PER_DAY; }

    /** Trừ phạt vào số dư trước; phần còn lại ghi nợ. Trả về {trừ từ số dư, ghi nợ}. */
    public static long[] settleFine(long fine, long balance) {
        long fromBalance = Math.min(Math.max(balance, 0), fine);
        return new long[]{fromBalance, fine - fromBalance};
    }

    public static boolean isExpired(SmartCard c, long now) {
        return c.status == CardStatus.EXPIRED || (c.expiresAt > 0 && c.expiresAt < now);
    }

    public static Eligibility checkBorrow(SmartCard c, List<Loan> activeLoans, long now) {
        Eligibility e = new Eligibility();
        boolean active = c.status == CardStatus.ACTIVE;
        e.checks.add(new Eligibility.Check("Trạng thái thẻ", c.status.label, active));
        boolean notExpired = !isExpired(c, now);
        e.checks.add(new Eligibility.Check("Hạn sử dụng thẻ", notExpired ? "Đến " + Fmt.date(c.expiresAt) : "Đã hết hạn", notExpired));
        boolean pinOk = c.pinTriesLeft > 0 && c.status != CardStatus.PIN_BLOCKED;
        e.checks.add(new Eligibility.Check("PIN", pinOk ? c.pinTriesLeft + "/3 lần thử" : "Đã khóa", pinOk));
        int n = activeLoans.size();
        e.checks.add(new Eligibility.Check("Số sách đang mượn", n + "/" + MAX_LOANS, n < MAX_LOANS));
        int overdue = 0;
        for (Loan l : activeLoans) if (l.isOverdue(now)) overdue++;
        e.checks.add(new Eligibility.Check("Sách quá hạn", overdue == 0 ? "Không có" : overdue + " cuốn", overdue == 0));
        e.checks.add(new Eligibility.Check("Nợ phạt", Fmt.money(c.debt) + (c.debt > DEBT_LIMIT ? " > 50.000đ" : " ≤ 50.000đ"), c.debt <= DEBT_LIMIT));
        return e;
    }

    /** null nếu hợp lệ, ngược lại là thông điệp lỗi. */
    public static String validateTopUp(long balance, long amount) {
        if (amount <= 0) return "Số tiền nạp phải lớn hơn 0.";
        if (amount < MIN_TOP_UP) return "Số tiền nạp tối thiểu 10.000đ.";
        if (amount % 1000 != 0) return "Số tiền nạp phải là bội số của 1.000đ.";
        if (balance + amount > MAX_BALANCE) {
            return "Vượt số dư tối đa 5.000.000đ. Chỉ có thể nạp thêm " + Fmt.money(MAX_BALANCE - balance) + ".";
        }
        return null;
    }

    public static String validateFinePayment(long balance, long debt, long amount) {
        if (debt <= 0) return "Thẻ không có nợ phạt.";
        if (amount <= 0) return "Số tiền thanh toán phải lớn hơn 0.";
        if (amount > debt) return "Không được thanh toán vượt số nợ (" + Fmt.money(debt) + ").";
        if (amount > balance) return "Số dư không đủ (" + Fmt.money(balance) + "). Cần nạp tiền trước — nạp tiền là giao dịch riêng.";
        return null;
    }
}
