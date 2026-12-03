package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentQuery;
import com.smartlibrary.app.repository.ReaderRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.SessionManager;

import java.util.List;

/** Chế độ Demo — dữ liệu mẫu trong bộ nhớ, KHÔNG phải dữ liệu Backend. */
public class MockReaderRepository implements ReaderRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void list(String q, String f, RepoCallback<List<Reader>> cb) { MockExecutor.read(() -> be.listReaders(q, f), cb); }

    @Override
    public void search(StudentQuery q, RepoCallback<Page<Reader>> cb) {
        MockExecutor.read(() -> {
            Result<List<Reader>> all = be.listReaders(q.keyword, q.demoFilter);
            if (!all.isOk()) return Result.<Page<Reader>>fail(all.code, all.message);
            int from = Math.min(q.page * q.size, all.data.size());
            int to = Math.min(from + q.size, all.data.size());
            int pages = (all.data.size() + q.size - 1) / q.size;
            return Result.ok(new Page<>(all.data.subList(from, to), q.page, q.size, all.data.size(), pages));
        }, cb);
    }

    @Override public void get(String id, RepoCallback<Reader> cb) { MockExecutor.read(() -> be.getReader(id), cb); }

    @Override
    public void me(RepoCallback<Reader> cb) {
        String id = SessionManager.get().readerId();
        MockExecutor.read(() -> be.getReader(id), cb);
    }

    @Override public void create(Reader r, RepoCallback<Reader> cb) { MockExecutor.quick(() -> be.saveReader(r), cb); }

    @Override
    public void update(String id, Reader changes, RepoCallback<Reader> cb) {
        MockExecutor.quick(() -> {
            Result<Reader> cur = be.getReader(id);
            if (!cur.isOk()) return cur;
            Reader r = cur.data.copy();
            if (changes.fullName != null) r.fullName = changes.fullName;
            if (changes.email != null) r.email = changes.email;
            if (changes.phone != null) r.phone = changes.phone;
            if (changes.faculty != null) r.faculty = changes.faculty;
            if (changes.cohort != null) r.cohort = changes.cohort;
            return be.saveReader(r);
        }, cb);
    }
}
