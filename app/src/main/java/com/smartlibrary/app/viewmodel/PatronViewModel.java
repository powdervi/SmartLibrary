package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.model.StudentQuery;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

import java.util.ArrayList;
import java.util.List;

public class PatronViewModel extends BaseViewModel {
    /** Danh sách đã tải (cộng dồn các trang). */
    public final MutableLiveData<Result<List<Reader>>> readers = new MutableLiveData<>();
    /** Trang cuối cùng đã tải (tổng số, còn trang sau hay không). */
    public final MutableLiveData<Page<Reader>> lastPage = new MutableLiveData<>();
    /** Lỗi khi tải thêm trang (giữ nguyên danh sách đã có). */
    public final MutableLiveData<Event<String>> pageError = new MutableLiveData<>();
    public final MutableLiveData<Result<Reader>> reader = new MutableLiveData<>();
    public final MutableLiveData<Result<SmartCard>> card = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Loan>>> loans = new MutableLiveData<>();
    private final MutableLiveData<Event<Result<Reader>>> saved = new MutableLiveData<>();

    private final List<Reader> loaded = new ArrayList<>();
    private StudentQuery query;
    /** Tăng mỗi lần tìm mới; phản hồi của lần tìm cũ về muộn sẽ bị bỏ qua. */
    private int generation;
    private boolean loadingMore;

    public LiveData<Event<Result<Reader>>> saved() { return saved; }

    /** Tìm mới từ trang 0. filter: Remote "all|account|noaccount"; Demo "all|card|nocard". */
    public void search(String keyword, String filter) {
        StudentQuery q = new StudentQuery();
        q.keyword = keyword;
        if ("account".equals(filter)) q.hasAccount = true;
        else if ("noaccount".equals(filter)) q.hasAccount = false;
        q.demoFilter = filter;
        query = q;
        loaded.clear();
        loadingMore = false;
        int gen = ++generation;
        RepositoryProvider.readers().search(q, r -> {
            if (gen != generation) return;
            if (!r.isOk()) { readers.setValue(Result.httpFail(r.httpStatus, r.code, r.message, r.fieldErrors)); return; }
            loaded.addAll(r.data.items);
            lastPage.setValue(r.data);
            readers.setValue(Result.ok(new ArrayList<>(loaded)));
        });
    }

    /** Tải trang kế tiếp (phân trang phía Backend). */
    public void loadMore() {
        Page<Reader> last = lastPage.getValue();
        if (query == null || loadingMore || last == null || !last.hasNext()) return;
        StudentQuery q = query.copy();
        q.page = last.number + 1;
        loadingMore = true;
        int gen = generation;
        RepositoryProvider.readers().search(q, r -> {
            if (gen != generation) return;
            loadingMore = false;
            if (!r.isOk()) { pageError.setValue(new Event<>(r.message)); return; }
            loaded.addAll(r.data.items);
            lastPage.setValue(r.data);
            readers.setValue(Result.ok(new ArrayList<>(loaded)));
        });
    }

    /** Danh sách gọn cho luồng Phát hành thẻ (Chế độ mô phỏng) — luôn dùng bộ dữ liệu demo. */
    public void list(String q, String filter) { load(readers, cb -> RepositoryProvider.demoReaders().list(q, filter, cb)); }

    public boolean isLoadingMore() { return loadingMore; }

    public void get(String id) {
        load(reader, cb -> RepositoryProvider.readers().get(id, cb));
        // Thẻ & mượn trả chưa có Backend: chỉ tải ở Chế độ Demo, tránh ghép dữ liệu mock với hồ sơ thật.
        if (!RepositoryProvider.isRemoteStudents()) {
            load(card, cb -> RepositoryProvider.cards().ofReader(id, cb));
            load(loans, cb -> RepositoryProvider.loans().loansOfReader(id, true, cb));
        }
    }

    /** Hồ sơ sinh viên đang đăng nhập (GET /students/me ở chế độ Remote). */
    public void me() { load(reader, cb -> RepositoryProvider.readers().me(cb)); }

    public void create(Reader r) { action(saved, cb -> RepositoryProvider.readers().create(r, cb)); }

    /** changes: chỉ các trường đã đổi khác null. */
    public void update(String id, Reader changes) { action(saved, cb -> RepositoryProvider.readers().update(id, changes, cb)); }
}
