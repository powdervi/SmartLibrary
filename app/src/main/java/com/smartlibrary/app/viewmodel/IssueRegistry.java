package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Các lần phát hành trong tiến trình app (RAM) — sống qua việc rời/quay lại màn hình, xoay màn hình; mất khi app bị
 * đóng (khi đó chỉ còn dấu vết không bí mật trong {@link PendingIssueStore}).
 * <ul>
 *   <li>Một sinh viên tối đa một flow chưa kết thúc; không cho tạo flow mới khi flow cũ {@link IssueFlow#blocksNewIssue()}.</li>
 *   <li>Toàn app tối đa một ISSUE/reconcile đang chạy (một reader).</li>
 * </ul>
 */
public final class IssueRegistry {
    private static final IssueRegistry INSTANCE = new IssueRegistry(new PendingIssueStore.Memory(), new SecureRandom());

    private final Map<Long, IssueFlow> flows = new HashMap<>();
    private final SecureRandom random;
    private PendingIssueStore store;
    private boolean persistentStore;

    IssueRegistry(PendingIssueStore store, SecureRandom random) {
        this.store = store;
        this.random = random;
    }

    public static IssueRegistry get() { return INSTANCE; }

    /** Gắn kho lưu bền (gọi một lần từ UI có Context). */
    public synchronized void attachStore(PendingIssueStore s) {
        if (persistentStore) return;
        store = s;
        persistentStore = true;
    }

    /** Flow hiện có cho sinh viên (RAM, hoặc khôi phục từ dấu vết lưu bền). */
    @Nullable
    public synchronized IssueFlow find(long studentId) {
        IssueFlow f = flows.get(studentId);
        if (f != null) return f;
        PendingIssueStore.Entry e = store.get(studentId);
        if (e == null) return null;
        f = new IssueFlow(e, store);
        flows.put(studentId, f);
        return f;
    }

    /** Có ISSUE/reconcile nào đang chạy (chặn gửi đồng thời). */
    public synchronized boolean anyBusy() {
        for (IssueFlow f : flows.values()) if (f.isBusy()) return true;
        return false;
    }

    /**
     * Bắt đầu lần phát hành mới: sinh key + PUK. null nếu sinh viên đang có flow chặn phát hành
     * (đã gửi mà chưa có kết quả cuối). Flow READY cũ (chưa gửi) bị huỷ và thay thế.
     */
    @Nullable
    public synchronized IssueFlow start(IssueCardDraft.Command cmd) {
        IssueFlow old = find(cmd.studentId);
        if (old != null && old.blocksNewIssue()) {
            cmd.wipe();
            return null;
        }
        if (old != null) old.cancel();
        IssueFlow f = new IssueFlow(cmd, store, random);
        flows.put(cmd.studentId, f);
        return f;
    }

    /** Gửi/gửi lại ISSUE — từ chối nếu đang có ISSUE/reconcile khác chạy (không gửi đồng thời). */
    public synchronized boolean send(IssueFlow f, com.smartlibrary.app.repository.CardIssueRepository repo) {
        if (anyBusy()) return false;
        return f.send(repo);
    }

    /** Đối soát — cùng ràng buộc không chạy đồng thời. */
    public synchronized boolean reconcile(IssueFlow f, com.smartlibrary.app.repository.CardIssueRepository repo,
                                          @Nullable String sessionId) {
        if (anyBusy()) return false;
        return f.reconcile(repo, sessionId);
    }

    /** Bỏ flow đã kết thúc/chưa gửi khỏi RAM (dọn sau khi rời màn hình kết quả). */
    public synchronized void forget(long studentId) {
        IssueFlow f = flows.get(studentId);
        if (f == null) return;
        if (f.blocksNewIssue()) return;
        f.cancel();
        flows.remove(studentId);
    }

    /** Đăng xuất / hết phiên: xoá PIN/PUK của mọi flow. */
    public synchronized void wipeSecrets() {
        List<Long> drop = new ArrayList<>();
        for (Map.Entry<Long, IssueFlow> e : flows.entrySet()) {
            e.getValue().wipeSecrets();
            if (!e.getValue().blocksNewIssue()) drop.add(e.getKey());
        }
        for (Long k : drop) flows.remove(k);
    }
}
