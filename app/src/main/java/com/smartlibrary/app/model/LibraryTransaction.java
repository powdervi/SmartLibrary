package com.smartlibrary.app.model;

/** Bản ghi nhật ký giao dịch dài hạn phía Backend (biên lai điện tử). */
public class LibraryTransaction {
    public String id;
    public TxType type;
    public TxStatus status;
    public String cardId;
    public String cardNo;
    public String readerId;
    public String readerName;
    /** Số tiền dương; dấu do loại giao dịch quyết định. */
    public long amount;
    public long balanceBefore;
    public long balanceAfter;
    public long debtBefore;
    public long debtAfter;
    public int counterBefore;
    public int counterAfter;
    public long time;
    public String detail;
    public String bookTitle;
    public String copyId;
    public String loanId;
    public long dueAt;
    public long fine;
    public long finePaidFromBalance;
    public long fineToDebt;
    public String operator;
    public String note;

    /** Số tiền có dấu ảnh hưởng tới số dư (để hiển thị). */
    public long signedAmount() {
        switch (type) {
            case TOP_UP: return amount;
            case PAY_FINE: return -amount;
            case RETURN: return -fine;
            default: return 0;
        }
    }

    public LibraryTransaction copy() {
        LibraryTransaction t = new LibraryTransaction();
        t.id = id; t.type = type; t.status = status; t.cardId = cardId; t.cardNo = cardNo; t.readerId = readerId;
        t.readerName = readerName; t.amount = amount; t.balanceBefore = balanceBefore; t.balanceAfter = balanceAfter;
        t.debtBefore = debtBefore; t.debtAfter = debtAfter; t.counterBefore = counterBefore;
        t.counterAfter = counterAfter; t.time = time; t.detail = detail; t.bookTitle = bookTitle;
        t.copyId = copyId; t.loanId = loanId; t.dueAt = dueAt; t.fine = fine;
        t.finePaidFromBalance = finePaidFromBalance; t.fineToDebt = fineToDebt; t.operator = operator; t.note = note;
        return t;
    }
}
