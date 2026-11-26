package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Reader;

import java.util.List;

/** /api/readers */
public interface ReaderRepository {
    void list(String query, String filter, RepoCallback<List<Reader>> cb);

    void get(String id, RepoCallback<Reader> cb);

    void save(Reader reader, RepoCallback<Reader> cb);
}
