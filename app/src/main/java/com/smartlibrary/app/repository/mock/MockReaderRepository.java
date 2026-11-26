package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.repository.ReaderRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

public class MockReaderRepository implements ReaderRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void list(String q, String f, RepoCallback<List<Reader>> cb) { MockExecutor.read(() -> be.listReaders(q, f), cb); }

    @Override public void get(String id, RepoCallback<Reader> cb) { MockExecutor.read(() -> be.getReader(id), cb); }

    @Override public void save(Reader r, RepoCallback<Reader> cb) { MockExecutor.quick(() -> be.saveReader(r), cb); }
}
