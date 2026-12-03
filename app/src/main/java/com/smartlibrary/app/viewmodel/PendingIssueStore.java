package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Dấu vết KHÔNG BÍ MẬT của một lần phát hành đã gửi nhưng chưa có kết quả cuối (M2 v1.0 §1.5, §5; yêu cầu
 * "app bị đóng → không tạo ISSUE mới cho cùng sinh viên khi chưa xác minh kết quả cũ").
 * <p>Chỉ lưu {@code studentId}, {@code idempotencyKey} và {@code operationId} (nếu đã biết). <b>Không bao giờ</b>
 * lưu PIN/PUK. Ghi trước khi gửi ISSUE, xoá khi có kết quả cuối (thành công / thất bại chắc chắn).</p>
 */
public interface PendingIssueStore {
    final class Entry {
        public final long studentId;
        public final String idempotencyKey;
        /** -1 nếu chưa biết (mất phản hồi trước khi Backend trả {@code details.operationId}). */
        public final long operationId;

        public Entry(long studentId, String idempotencyKey, long operationId) {
            this.studentId = studentId;
            this.idempotencyKey = idempotencyKey;
            this.operationId = operationId;
        }
    }

    void put(Entry e);

    @Nullable Entry get(long studentId);

    void remove(long studentId);

    /** Bản trong RAM (test / trước khi gắn bản lưu bền). */
    final class Memory implements PendingIssueStore {
        private final Map<Long, Entry> map = new HashMap<>();

        @Override public synchronized void put(Entry e) { map.put(e.studentId, e); }

        @Nullable @Override public synchronized Entry get(long studentId) { return map.get(studentId); }

        @Override public synchronized void remove(long studentId) { map.remove(studentId); }
    }
}
