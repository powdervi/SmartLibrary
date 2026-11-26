package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.BookRepository;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

import java.util.List;

public class BookViewModel extends BaseViewModel {
    private final BookRepository repo = RepositoryProvider.books();
    public final MutableLiveData<Result<List<Book>>> books = new MutableLiveData<>();
    public final MutableLiveData<Result<Book>> book = new MutableLiveData<>();
    public final MutableLiveData<Result<List<BookCopy>>> copies = new MutableLiveData<>();
    private final MutableLiveData<Event<Result<Book>>> savedBook = new MutableLiveData<>();
    private final MutableLiveData<Event<Result<BookCopy>>> savedCopy = new MutableLiveData<>();

    public LiveData<Event<Result<Book>>> savedBook() { return savedBook; }

    public LiveData<Event<Result<BookCopy>>> savedCopy() { return savedCopy; }

    public void list(String q, String cat) { load(books, cb -> repo.list(q, cat, cb)); }

    public void get(String id) {
        load(book, cb -> repo.get(id, cb));
        load(copies, cb -> repo.copies(id, cb));
    }

    public void borrowable(String q) { load(copies, cb -> repo.borrowableCopies(q, cb)); }

    public void saveBook(Book b, int initial) { action(savedBook, cb -> repo.save(b, initial, cb)); }

    public void saveCopy(String bookId, String copyId, String shelf, CopyStatus st) {
        action(savedCopy, cb -> repo.saveCopy(bookId, copyId, shelf, st, cb));
    }

    public String nextCopyId(String bookId) { return repo.nextCopyId(bookId); }
}
