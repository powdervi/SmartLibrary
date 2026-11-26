package com.smartlibrary.app.model;

/** Đầu sách. Bìa được vẽ từ màu nền/màu chữ khi không có ảnh. */
public class Book {
    public String id;
    public String title;
    public String author;
    public String category;
    public int coverBg;
    public int coverFg;
    public int rating;
    public int pages;
    public int year;
    public String isbn;
    public String publisher;
    public String description;
    public String coverUri;
    public boolean isNew;
    // Backend tính sẵn
    public int totalCopies;
    public int availableCopies;

    public Book copy() {
        Book b = new Book();
        b.id = id; b.title = title; b.author = author; b.category = category; b.coverBg = coverBg;
        b.coverFg = coverFg; b.rating = rating; b.pages = pages; b.year = year; b.isbn = isbn;
        b.publisher = publisher; b.description = description; b.coverUri = coverUri; b.isNew = isNew;
        b.totalCopies = totalCopies; b.availableCopies = availableCopies;
        return b;
    }
}
