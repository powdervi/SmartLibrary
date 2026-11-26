package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.ApiEnvelope;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.BookRequest;
import com.smartlibrary.app.network.dto.CopyRequest;
import com.smartlibrary.app.repository.BookRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Triển khai Retrofit mẫu cho BookRepository — dùng khi ApiConfig.USE_MOCK = false.
 * Các repository khác theo đúng khuôn mẫu này.
 */
public class RemoteBookRepository implements BookRepository {
    private final ApiService api = ApiClient.service();

    static <T> Callback<ApiEnvelope<T>> adapt(RepoCallback<T> cb) {
        return new Callback<ApiEnvelope<T>>() {
            @Override
            public void onResponse(Call<ApiEnvelope<T>> call, Response<ApiEnvelope<T>> response) {
                ApiEnvelope<T> body = response.body();
                if (!response.isSuccessful() || body == null) {
                    cb.onResult(Result.fail("HTTP_" + response.code(), "Máy chủ trả lỗi " + response.code() + "."));
                } else if (!body.success) {
                    cb.onResult(Result.fail(body.code, body.message));
                } else {
                    cb.onResult(Result.ok(body.data));
                }
            }

            @Override
            public void onFailure(Call<ApiEnvelope<T>> call, Throwable t) {
                cb.onResult(Result.fail("NETWORK", "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại."));
            }
        };
    }

    @Override public void list(String q, String c, RepoCallback<List<Book>> cb) { api.books(q, c).enqueue(adapt(cb)); }

    @Override public void get(String id, RepoCallback<Book> cb) { api.book(id).enqueue(adapt(cb)); }

    @Override
    public void save(Book b, int n, RepoCallback<Book> cb) {
        BookRequest req = new BookRequest(b, n);
        (b.id == null ? api.createBook(req) : api.updateBook(b.id, req)).enqueue(adapt(cb));
    }

    @Override public void copies(String bookId, RepoCallback<List<BookCopy>> cb) { api.copies(bookId).enqueue(adapt(cb)); }

    @Override public void borrowableCopies(String q, RepoCallback<List<BookCopy>> cb) { api.borrowableCopies(q).enqueue(adapt(cb)); }

    @Override
    public void saveCopy(String bookId, String copyId, String shelf, CopyStatus st, RepoCallback<BookCopy> cb) {
        api.saveCopy(bookId, new CopyRequest(copyId, shelf, st.name())).enqueue(adapt(cb));
    }

    /** Mã bản sao do Backend cấp khi lưu. */
    @Override public String nextCopyId(String bookId) { return "Tự động cấp"; }
}
