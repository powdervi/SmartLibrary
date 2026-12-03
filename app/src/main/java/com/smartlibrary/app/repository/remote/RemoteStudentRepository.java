package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentQuery;
import com.smartlibrary.app.network.ApiEnvelope;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.CreateStudentRequest;
import com.smartlibrary.app.network.dto.StudentResponse;
import com.smartlibrary.app.network.dto.UpdateStudentRequest;
import com.smartlibrary.app.repository.ReaderRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.ArrayList;
import java.util.List;

/** Hồ sơ sinh viên qua REST /api/v1/students (HTTP Basic do BasicAuthInterceptor gắn). */
public class RemoteStudentRepository implements ReaderRepository {
    public static final String INVALID_SORT = "INVALID_SORT";

    private final ApiService api;
    private final RemoteCalls calls;

    public RemoteStudentRepository(ApiService api, RemoteCalls calls) {
        this.api = api;
        this.calls = calls;
    }

    static Reader toReader(StudentResponse s) {
        Reader r = new Reader();
        r.id = s.id == null ? null : String.valueOf(s.id);
        r.studentCode = s.studentCode;
        r.fullName = s.fullName;
        r.dateOfBirth = s.dateOfBirth;
        r.classDepartment = s.classDepartment;
        r.faculty = s.classDepartment;
        r.avatarUrl = s.avatarUrl;
        r.userId = s.userId;
        r.createdAt = s.createdAt;
        r.updatedAt = s.updatedAt;
        return r;
    }

    static Page<Reader> toPage(ApiEnvelope<List<StudentResponse>> env) {
        List<Reader> items = new ArrayList<>();
        for (StudentResponse s : env.data) items.add(toReader(s));
        ApiEnvelope.PageMeta p = env.page;
        if (p == null) return new Page<>(items, 0, items.size(), items.size(), 1);
        return new Page<>(items, p.number, p.size, p.totalElements, p.totalPages);
    }

    private static String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    @Override
    public void list(String query, String filter, RepoCallback<List<Reader>> cb) {
        StudentQuery q = new StudentQuery();
        q.keyword = query;
        search(q, r -> cb.onResult(r.isOk() ? Result.ok(r.data.items) : Result.httpFail(r.httpStatus, r.code, r.message, r.fieldErrors)));
    }

    @Override
    public void search(StudentQuery q, RepoCallback<Page<Reader>> cb) {
        if (!StudentQuery.isValidSort(q.sort)) {
            cb.onResult(Result.fail(INVALID_SORT, "Tham số sắp xếp không được Backend hỗ trợ."));
            return;
        }
        calls.enqueue(api.searchStudents(blankToNull(q.keyword), blankToNull(q.classDepartment), q.hasAccount,
                q.page, q.size, q.sort), RemoteStudentRepository::toPage, cb);
    }

    @Override
    public void get(String id, RepoCallback<Reader> cb) {
        long sid;
        try {
            sid = Long.parseLong(id);
        } catch (NumberFormatException | NullPointerException e) {
            cb.onResult(Result.fail(Result.NOT_FOUND, "Không tìm thấy sinh viên."));
            return;
        }
        calls.enqueueData(api.student(sid), RemoteStudentRepository::toReader, cb);
    }

    @Override
    public void me(RepoCallback<Reader> cb) {
        calls.enqueueData(api.myStudentProfile(), RemoteStudentRepository::toReader, cb);
    }

    @Override
    public void create(Reader r, RepoCallback<Reader> cb) {
        CreateStudentRequest req = new CreateStudentRequest();
        req.studentCode = blankToNull(r.studentCode);
        req.fullName = blankToNull(r.fullName);
        req.dateOfBirth = blankToNull(r.dateOfBirth);
        req.classDepartment = blankToNull(r.classDepartment);
        req.avatarUrl = blankToNull(r.avatarUrl);
        calls.enqueueData(api.createStudent(req), RemoteStudentRepository::toReader, cb);
    }

    @Override
    public void update(String id, Reader changes, RepoCallback<Reader> cb) {
        UpdateStudentRequest req = new UpdateStudentRequest();
        req.fullName = blankToNull(changes.fullName);
        req.dateOfBirth = blankToNull(changes.dateOfBirth);
        req.classDepartment = blankToNull(changes.classDepartment);
        req.avatarUrl = blankToNull(changes.avatarUrl);
        long sid;
        try {
            sid = Long.parseLong(id);
        } catch (NumberFormatException | NullPointerException e) {
            cb.onResult(Result.fail(Result.NOT_FOUND, "Không tìm thấy sinh viên."));
            return;
        }
        if (req.isEmpty()) { get(id, cb); return; }
        calls.enqueueData(api.updateStudent(sid, req), RemoteStudentRepository::toReader, cb);
    }
}
