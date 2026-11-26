package com.smartlibrary.app.model;

/** Lượt mượn. */
public class Loan {
    public String id;
    public String copyId;
    public String bookId;
    public String readerId;
    public String cardId;
    public String bookTitle;
    public String bookAuthor;
    public String readerName;
    public int coverBg;
    public int coverFg;
    public long borrowedAt;
    public long dueAt;
    public long returnedAt;
    public long fine;
    public long finePaidFromBalance;
    public long fineToDebt;
    public String borrowTxId;
    public String returnTxId;

    public boolean isActive() { return returnedAt == 0; }

    public boolean isOverdue(long now) { return isActive() && now > dueAt; }

    public Loan copy() {
        Loan l = new Loan();
        l.id = id; l.copyId = copyId; l.bookId = bookId; l.readerId = readerId; l.cardId = cardId;
        l.bookTitle = bookTitle; l.bookAuthor = bookAuthor; l.readerName = readerName; l.coverBg = coverBg;
        l.coverFg = coverFg; l.borrowedAt = borrowedAt; l.dueAt = dueAt; l.returnedAt = returnedAt;
        l.fine = fine; l.finePaidFromBalance = finePaidFromBalance; l.fineToDebt = fineToDebt;
        l.borrowTxId = borrowTxId; l.returnTxId = returnTxId;
        return l;
    }
}
