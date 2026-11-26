package com.smartlibrary.app.model;

/** Bản sao vật lý của một đầu sách (mã vạch BC-xxxx-yy). */
public class BookCopy {
    public String id;
    public String bookId;
    public String shelf;
    public CopyStatus status = CopyStatus.AVAILABLE;
    public String loanId;
    // Suy diễn
    public String bookTitle;
    public String bookAuthor;
    public int coverBg;
    public int coverFg;

    public BookCopy copy() {
        BookCopy c = new BookCopy();
        c.id = id; c.bookId = bookId; c.shelf = shelf; c.status = status; c.loanId = loanId;
        c.bookTitle = bookTitle; c.bookAuthor = bookAuthor; c.coverBg = coverBg; c.coverFg = coverFg;
        return c;
    }
}
