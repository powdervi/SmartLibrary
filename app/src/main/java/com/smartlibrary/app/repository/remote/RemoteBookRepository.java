package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.ApiEnvelope;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.BookRequest;
import com.smartlibrary.app.network.dto.CopyRequest;
import com.smartlibrary.app.repository.BookRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

import retrofit2.Call;

/**
 * Triển khai Retrofit cho BookRepository — dùng khi ApiConfig.USE_MOCK = false.
 * CHƯA ĐỐI CHIẾU: Backend hiện chưa có API sách; endpoint còn theo bản nháp cũ (xem ANDROID_API_INVENTORY).
 * Các repository khác theo đúng khuôn mẫu này.
 */
public class RemoteBookRepository implements BookRepository {
    private final ApiService api = ApiClient.service();
    private final RemoteCalls calls = new RemoteCalls(null);

    private <T> void adapt(Call<ApiEnvelope<T>> call, RepoCallback<T> cb) {
        calls.enqueueData(call, d -> d, cb);
    }

    @Override public void list(String q, String c, RepoCallback<List<Book>> cb) { adapt(api.books(q, c), cb); }

    @Override public void get(String id, RepoCallback<Book> cb) { adapt(api.book(id), cb); }

    @Override
    public void save(Book b, int n, RepoCallback<Book> cb) {
        BookRequest req = new BookRequest(b, n);
        adapt(b.id == null ? api.createBook(req) : api.updateBook(b.id, req), cb);
    }

    @Override public void copies(String bookId, RepoCallback<List<BookCopy>> cb) { adapt(api.copies(bookId), cb); }

    @Override public void borrowableCopies(String q, RepoCallback<List<BookCopy>> cb) { adapt(api.borrowableCopies(q), cb); }

    @Override
    public void saveCopy(String bookId, String copyId, String shelf, CopyStatus st, RepoCallback<BookCopy> cb) {
        adapt(api.saveCopy(bookId, new CopyRequest(copyId, shelf, st.name())), cb);
    }

    /** Mã bản sao do Backend cấp khi lưu. */
    @Override public String nextCopyId(String bookId) { return "Tự động cấp"; }
}
