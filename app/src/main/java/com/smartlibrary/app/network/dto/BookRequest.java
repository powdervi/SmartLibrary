package com.smartlibrary.app.network.dto;

import com.smartlibrary.app.model.Book;

public class BookRequest {
    public final Book book;
    public final int initialCopies;

    public BookRequest(Book book, int initialCopies) { this.book = book; this.initialCopies = initialCopies; }
}
