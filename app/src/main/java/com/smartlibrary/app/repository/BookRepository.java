package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;

import java.util.List;

/** /api/books, /api/books/{id}/copies */
public interface BookRepository {
    void list(String query, String category, RepoCallback<List<Book>> cb);

    void get(String id, RepoCallback<Book> cb);

    void save(Book book, int initialCopies, RepoCallback<Book> cb);

    void copies(String bookId, RepoCallback<List<BookCopy>> cb);

    void borrowableCopies(String query, RepoCallback<List<BookCopy>> cb);

    void saveCopy(String bookId, String copyId, String shelf, CopyStatus status, RepoCallback<BookCopy> cb);

    String nextCopyId(String bookId);
}
