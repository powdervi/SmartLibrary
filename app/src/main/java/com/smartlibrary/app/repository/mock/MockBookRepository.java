package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.repository.BookRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

public class MockBookRepository implements BookRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void list(String q, String c, RepoCallback<List<Book>> cb) { MockExecutor.read(() -> be.listBooks(q, c), cb); }

    @Override public void get(String id, RepoCallback<Book> cb) { MockExecutor.read(() -> be.getBook(id), cb); }

    @Override public void save(Book b, int n, RepoCallback<Book> cb) { MockExecutor.quick(() -> be.saveBook(b, n), cb); }

    @Override public void copies(String bookId, RepoCallback<List<BookCopy>> cb) { MockExecutor.read(() -> be.listCopies(bookId), cb); }

    @Override public void borrowableCopies(String q, RepoCallback<List<BookCopy>> cb) { MockExecutor.read(() -> be.listBorrowableCopies(q), cb); }

    @Override
    public void saveCopy(String bookId, String copyId, String shelf, CopyStatus st, RepoCallback<BookCopy> cb) {
        MockExecutor.quick(() -> be.saveCopy(bookId, copyId, shelf, st), cb);
    }

    @Override public String nextCopyId(String bookId) { return be.previewNextCopyId(bookId); }
}
