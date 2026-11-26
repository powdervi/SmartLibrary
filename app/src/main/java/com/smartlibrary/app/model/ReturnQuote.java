package com.smartlibrary.app.model;

/** Tính trước phí phạt khi trả sách. */
public class ReturnQuote {
    public Loan loan;
    public long returnAt;
    public long overdueMillis;
    public int overdueDays;
    public long fine;
    public long fromBalance;
    public long toDebt;
    public long balanceBefore;
    public long balanceAfter;
    public long debtBefore;
    public long debtAfter;
}
