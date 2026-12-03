package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.StudentQuery;

import java.util.List;

/**
 * Hồ sơ bạn đọc (sinh viên). Remote: /api/v1/students. "Reader" ở đây là ĐỘC GIẢ,
 * không phải đầu đọc thẻ (Card Reader).
 */
public interface ReaderRepository {
    /** Danh sách gọn (trang đầu) cho các màn chọn bạn đọc. */
    void list(String query, String filter, RepoCallback<List<Reader>> cb);

    /** Tìm kiếm có phân trang phía Backend (ADMIN). */
    void search(StudentQuery query, RepoCallback<Page<Reader>> cb);

    void get(String id, RepoCallback<Reader> cb);

    /** Hồ sơ của chính sinh viên đang đăng nhập (STUDENT) — Backend xác định theo tài khoản. */
    void me(RepoCallback<Reader> cb);

    /** Tạo mới (POST). */
    void create(Reader reader, RepoCallback<Reader> cb);

    /** Cập nhật một phần (PATCH): chỉ các trường khác null trong {@code changes} được gửi. */
    void update(String id, Reader changes, RepoCallback<Reader> cb);
}
