package com.smartlibrary.app.repository.remote;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.network.dto.CardSessionResponse;
import com.smartlibrary.app.network.dto.ChipStatusResponse;
import com.smartlibrary.app.network.dto.OpenCardSessionRequest;
import com.smartlibrary.app.network.dto.VirtualReaderResponse;
import com.smartlibrary.app.repository.CardSessionRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * Card Session qua REST (REST_API_CONTRACT_CURRENT §5). Không retry tự động: mỗi lời gọi chiếm đầu đọc
 * trên Backend, request đồng thời trên cùng phiên bị 409 CARD_READER_BUSY.
 */
public class RemoteCardSessionRepository implements CardSessionRepository {
    private final ApiService api;
    private final RemoteCalls calls;
    private final CredentialStore store;

    public RemoteCardSessionRepository(ApiService api, RemoteCalls calls, CredentialStore store) {
        this.api = api;
        this.calls = calls;
        this.store = store;
    }

    @Override
    public void readers(RepoCallback<List<VirtualReader>> cb) {
        calls.enqueueData(api.virtualReaders(), RemoteCardSessionRepository::toReaders, cb);
    }

    @Override
    public void open(@Nullable String readerName, RepoCallback<CardSession> cb) {
        calls.enqueueData(api.openCardSession(new OpenCardSessionRequest(readerName, null)),
                RemoteCardSessionRepository::toSession, cb);
    }

    @Override
    public void status(String sessionId, RepoCallback<ChipStatus> cb) {
        calls.enqueueData(api.cardSessionStatus(sessionId), RemoteCardSessionRepository::toStatus, cb);
    }

    /**
     * Credentials được chụp NGAY lúc gọi: đăng xuất ngay sau đó vẫn đóng được phiên.
     * 401 ở đây không làm hết phiên đăng nhập (thường là vừa đăng xuất).
     */
    @Override
    public void close(String sessionId, RepoCallback<Void> cb) {
        calls.enqueueNoContent(api.closeCardSession(sessionId, store.authorization()), false, cb);
    }

    static List<VirtualReader> toReaders(List<VirtualReaderResponse> in) {
        List<VirtualReader> out = new ArrayList<>();
        for (VirtualReaderResponse r : in) {
            if (r == null || r.name == null) continue;
            out.add(new VirtualReader(r.name, r.cardPresent, r.configured));
        }
        return out;
    }

    static CardSession toSession(CardSessionResponse r) {
        if (r.sessionId == null || r.sessionId.isEmpty()) throw new IllegalStateException("thiếu sessionId");
        return new CardSession(r.sessionId, r.readerName, r.connectionStatus, r.idleExpiresAt, toStatus(r.status));
    }

    static ChipStatus toStatus(ChipStatusResponse s) {
        if (s == null || s.cardUid == null || s.appletState == null) throw new IllegalStateException("thiếu trạng thái chip");
        return new ChipStatus(s.cardUid, s.appletState, s.pinTriesLeft, s.pukTriesLeft, s.readAt, s.cardId, s.studentId);
    }
}
