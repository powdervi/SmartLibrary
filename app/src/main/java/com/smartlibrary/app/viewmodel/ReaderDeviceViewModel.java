package com.smartlibrary.app.viewmodel;

import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

import java.util.List;

/**
 * Đầu đọc thẻ ảo (dùng chung toàn Activity).
 * <ul>
 *   <li><b>Remote</b> ({@link RepositoryProvider#isRemoteCardSession()}): Card Session thật qua REST —
 *       chọn Virtual Reader, Insert = POST /card-sessions, Eject = DELETE, đọc lại = GET status.
 *       Chỉ GET_STATUS; dữ liệu bảo vệ chưa đọc được (VERIFY_PIN chưa có trên Backend).</li>
 *   <li><b>Demo</b>: mô phỏng bằng {@code cards()} mock như trước.</li>
 * </ul>
 * Android không gửi APDU; Backend điều phối CardGateway.
 */
public class ReaderDeviceViewModel extends BaseViewModel {
    public enum State { EMPTY, PLACING, INSERTING, CONNECTING, CONNECTED, ERROR, REMOVING, REMOVED }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> state = new MutableLiveData<>(State.EMPTY);
    private final MutableLiveData<SmartCard> card = new MutableLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();
    /** Dữ liệu bảo vệ trên chip; null cho tới khi chủ thẻ xác thực PIN trong phiên cắm thẻ này. */
    private final MutableLiveData<CardProtectedData> secured = new MutableLiveData<>();
    private final MutableLiveData<Boolean> reading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> readError = new MutableLiveData<>();
    private String cardId;

    // ---- Remote: Card Session REST ----
    private final boolean remote = RepositoryProvider.isRemoteCardSession();
    private final CardSessionLifecycle life;
    private final MutableLiveData<CardSessionLifecycle> remoteSession = new MutableLiveData<>();
    private final MutableLiveData<List<VirtualReader>> readers = new MutableLiveData<>();
    private final MutableLiveData<Boolean> readersLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> readersError = new MutableLiveData<>();
    private String selectedReader;
    // ---- M2 (chờ hợp đồng): VERIFY_PIN → GET_INFO ----
    private final CardPinGate pinGate;
    private final MutableLiveData<CardPinGate> pinGateLive = new MutableLiveData<>();

    public ReaderDeviceViewModel() {
        if (remote) {
            life = new CardSessionLifecycle(RepositoryProvider.cardSessions());
            life.setListener(new CardSessionLifecycle.Listener() {
                @Override public void onChanged() { syncRemote(); }

                @Override public void onNotice(String message) { readError.setValue(new Event<>(message)); }
            });
            pinGate = new CardPinGate(RepositoryProvider.cardPin());
            pinGate.setListener(new CardPinGate.Listener() {
                @Override public void onChanged() { pinGateLive.setValue(pinGate); }

                @Override public void onSessionInvalid(Result<?> r) {
                    // Phiên không còn dùng được (404/MISMATCH/403/5xx): FAILED + DELETE best-effort; UI báo lỗi,
                    // người dùng cắm lại thẻ. Hồ sơ bảo vệ bị xoá qua syncRemote → pinGate.bind(null).
                    life.abandon(r);
                }
            });
            pinGateLive.setValue(pinGate);
        } else {
            life = null;
            pinGate = null;
        }
    }

    public boolean isRemote() { return remote; }

    /** Cổng dữ liệu bảo vệ (Remote). Hồ sơ chỉ có sau VERIFY_PIN; không phát giá trị ở Chế độ Demo. */
    public LiveData<CardPinGate> pinGate() { return pinGateLive; }

    /** VERIFY_PIN qua Backend (chờ hợp đồng M2). Mảng pin bị xoá sau khi gọi. */
    public boolean verifyPin(char[] pin) {
        if (!remote) { java.util.Arrays.fill(pin, '\0'); return false; }
        return pinGate.verify(pin);
    }

    public boolean reloadProtectedProfile() { return remote && pinGate.loadProfile(); }

    /**
     * M3-PIN: flow Đổi PIN gắn với phiên hiện tại (chụp sessionId + CardUID + CardID). Remote luôn dùng REST thật;
     * null ở Chế độ Demo. Backend đóng phiên (404/MISMATCH/UNKNOWN/mất reader/5xx) → bỏ phiên cục bộ như VERIFY_PIN.
     */
    @androidx.annotation.Nullable
    public ChangePinFlow newChangePinFlow(ChangePinFlow.Listener ui) {
        if (!remote) return null;
        ChangePinFlow f = new ChangePinFlow(life, RepositoryProvider.cardPinChange());
        f.setListener(new ChangePinFlow.Listener() {
            @Override public void onChanged() {
                ui.onChanged();
                if (f.state() == ChangePinFlow.State.SUCCEEDED && f.result() != null && f.result().pinVerified
                        && f.target() != null) {
                    pinGate.adoptVerified(f.target().sessionId, f.result().pinTriesLeft);
                }
            }

            @Override public void onSessionInvalid(Result<?> r) {
                life.abandon(r);
                ui.onSessionInvalid(r);
            }
        });
        return f;
    }

    // ---------- M3 FINAL: UNBLOCK / SET_INFO / SET_PHOTO / GET_PHOTO ----------

    private CardWriteFlow.PinSession pinSession() { return sid -> pinGate != null && pinGate.isVerifiedFor(sid); }

    /** Bọc listener: Backend đóng phiên → bỏ phiên cục bộ (DELETE best-effort), như VERIFY_PIN/CHANGE_PIN. */
    private CardWriteFlow.Listener wrap(CardWriteFlow f, CardWriteFlow.Listener ui, @androidx.annotation.Nullable Runnable onSuccess) {
        return new CardWriteFlow.Listener() {
            private boolean done;

            @Override public void onChanged() {
                if (!done && onSuccess != null && f.state() == CardWriteFlow.State.SUCCEEDED) {
                    done = true;
                    onSuccess.run();
                }
                ui.onChanged();
            }

            @Override public void onSessionInvalid(Result<?> r) {
                life.abandon(r);
                ui.onSessionInvalid(r);
            }
        };
    }

    /** Mở khoá bằng PUK; thành công → cổng PIN về LOCKED + đọc lại GET_STATUS (lệnh đọc) để cập nhật trạng thái thẻ. */
    @androidx.annotation.Nullable
    public UnblockFlow newUnblockFlow(CardWriteFlow.Listener ui) {
        if (!remote) return null;
        UnblockFlow f = new UnblockFlow(life, RepositoryProvider.cardUnblock());
        f.setListener(wrap(f, ui, () -> {
            if (f.target() == null) return;
            pinGate.afterUnblock(f.target().sessionId, f.result() == null ? -1 : f.result().pinTriesLeft);
            life.refresh();
        }));
        return f;
    }

    /** Sửa hồ sơ trên chip; thành công → đọc lại GET_INFO. */
    @androidx.annotation.Nullable
    public ProfileWriteFlow newProfileWriteFlow(CardWriteFlow.Listener ui) {
        if (!remote) return null;
        ProfileWriteFlow f = new ProfileWriteFlow(life, RepositoryProvider.cardProfileWrite(), pinSession(), pinGate.profile());
        f.setListener(wrap(f, ui, () -> { if (f.target() != null) pinGate.rereadAfterWrite(f.target().sessionId); }));
        return f;
    }

    @androidx.annotation.Nullable
    public PhotoWriteFlow newPhotoWriteFlow(CardWriteFlow.Listener ui) {
        if (!remote) return null;
        PhotoWriteFlow f = new PhotoWriteFlow(life, RepositoryProvider.cardPhoto(), pinSession());
        f.setListener(wrap(f, ui, null));
        return f;
    }

    @androidx.annotation.Nullable
    public PhotoReadFlow newPhotoReadFlow(CardWriteFlow.Listener ui) {
        if (!remote) return null;
        PhotoReadFlow f = new PhotoReadFlow(life, RepositoryProvider.cardPhoto(), pinSession());
        f.setListener(new CardWriteFlow.Listener() {
            @Override public void onChanged() { ui.onChanged(); }

            @Override public void onSessionInvalid(Result<?> r) {
                life.abandon(r);
                ui.onSessionInvalid(r);
            }
        });
        return f;
    }

    public LiveData<CardSessionLifecycle> remoteSession() { return remoteSession; }

    /** Vòng đời phiên (Remote) cho các cổng kiểm tra như {@link IssueSessionGate}; null ở Chế độ Demo. */
    @androidx.annotation.Nullable public CardSessionLifecycle sessionLifecycle() { return life; }

    public LiveData<List<VirtualReader>> readers() { return readers; }

    public LiveData<Boolean> readersLoading() { return readersLoading; }

    public LiveData<String> readersError() { return readersError; }

    public String selectedReader() { return selectedReader; }

    public void selectReader(String name) {
        selectedReader = name;
        readers.setValue(readers.getValue());
    }

    /** GET /api/v1/virtual-readers (không chiếm đầu đọc). */
    public void loadReaders() {
        if (!remote || Boolean.TRUE.equals(readersLoading.getValue())) return;
        readersLoading.setValue(true);
        RepositoryProvider.cardSessions().readers(r -> {
            readersLoading.setValue(false);
            if (!r.isOk()) {
                readersError.setValue(r.message);
                return;
            }
            readersError.setValue(null);
            String keep = null, configured = null;
            for (VirtualReader v : r.data) {
                if (v.name.equals(selectedReader)) keep = v.name;
                if (v.configured && configured == null) configured = v.name;
            }
            selectedReader = keep != null ? keep : configured;
            readers.setValue(r.data);
        });
    }

    /** Insert: POST /card-sessions trên đầu đọc đã chọn. Bỏ qua nếu đang có phiên/thao tác. */
    public boolean openSession() {
        return remote && life.open(selectedReader);
    }

    /** GET status (người dùng chủ động; không polling). */
    public void refreshStatus() { if (remote) life.refresh(); }

    /** Sau lỗi/đã rút: về màn chọn đầu đọc. */
    public void acknowledge() {
        if (!remote) { reset(); return; }
        life.acknowledge();
        loadReaders();
    }

    /** 401 toàn cục: credentials đã mất, chỉ bỏ phiên cục bộ. */
    public void dropLocalSession() {
        if (!remote) { reset(); return; }
        life.dropLocal();
        syncRemote();
    }

    private void syncRemote() {
        State st;
        switch (life.phase()) {
            case OPENING: st = State.CONNECTING; break;
            case CONNECTED: st = State.CONNECTED; break;
            case CLOSING: st = State.REMOVING; break;
            case CLOSED: st = State.REMOVED; break;
            case FAILED: st = State.ERROR; break;
            default: st = State.EMPTY;
        }
        error.setValue(life.errorMessage());
        // Trạng thái xác thực PIN chỉ sống trong đúng phiên đang CONNECTED; mọi trường hợp khác xoá hồ sơ.
        CardSession cs = life.session();
        if (st == State.CONNECTED && cs != null) pinGate.bind(cs.sessionId, cs.status);
        else pinGate.bind(null, null);
        remoteSession.setValue(life);
        if (state.getValue() != st) state.setValue(st);
    }

    public LiveData<State> state() { return state; }

    public LiveData<SmartCard> card() { return card; }

    public LiveData<String> error() { return error; }

    public LiveData<CardProtectedData> secured() { return secured; }

    public LiveData<Boolean> reading() { return reading; }

    public LiveData<Event<String>> readError() { return readError; }

    /** Sau khi PIN đúng: Backend đọc dữ liệu bảo vệ qua CardGateway (mã phiên bị tiêu thụ). */
    public void readProtected(String token) {
        if (remote) return; // VERIFY_PIN/GET_INFO chưa có trên Backend (M7)
        String id = cardId;
        if (id == null || state.getValue() != State.CONNECTED) return;
        reading.setValue(true);
        RepositoryProvider.cards().readProtected(id, token, r -> {
            reading.setValue(false);
            if (!id.equals(cardId) || state.getValue() != State.CONNECTED) return;
            if (r.isOk()) secured.setValue(r.data);
            else readError.setValue(new Event<>(r.message));
        });
    }

    private void lock() { if (secured.getValue() != null) secured.setValue(null); }

    public String connectedCardId() { return remote ? null : state.getValue() == State.CONNECTED ? cardId : null; }

    public SmartCard connectedCard() { return remote ? null : state.getValue() == State.CONNECTED ? card.getValue() : null; }

    /** Đặt thẻ → cắm vào khe → Backend kết nối → kết quả. */
    public void insert(SmartCard c) {
        if (remote) return;
        main.removeCallbacksAndMessages(null);
        cardId = c.id;
        lock();
        card.setValue(c);
        state.setValue(State.PLACING);
        main.postDelayed(() -> state.setValue(State.INSERTING), 380);
        main.postDelayed(this::connect, 1050);
    }

    public void retry() { if (remote) openSession(); else connect(); }

    private void connect() {
        state.setValue(State.CONNECTING);
        RepositoryProvider.cards().readInserted(cardId, r -> {
            if (state.getValue() != State.CONNECTING) return;
            if (r.isOk()) {
                card.setValue(r.data);
                state.setValue(State.CONNECTED);
            } else {
                error.setValue(r.message);
                state.setValue(State.ERROR);
            }
        });
    }

    /** Làm mới thông tin thẻ đang cắm sau mỗi giao dịch. */
    public void refresh() {
        if (remote) return; // không tự gọi đầu đọc thật khi dữ liệu mock thay đổi
        if (state.getValue() != State.CONNECTED || cardId == null) return;
        RepositoryProvider.cards().get(cardId, r -> {
            if (!r.isOk() || state.getValue() != State.CONNECTED) return;
            // Dữ liệu trên chip đã thay đổi (counter tăng) → cần xác thực PIN lại để đọc.
            CardProtectedData d = secured.getValue();
            if (d != null && d.card.counter != r.data.counter) lock();
            card.setValue(r.data);
        });
    }

    public void eject() {
        if (remote) { life.close(); return; }
        main.removeCallbacksAndMessages(null);
        lock();
        state.setValue(State.REMOVING);
        main.postDelayed(() -> { cardId = null; state.setValue(State.REMOVED); }, 650);
    }

    /** Đăng xuất/đặt lại: Remote = DELETE phiên best-effort (gọi TRƯỚC khi xoá credentials). */
    public void reset() {
        if (remote) {
            life.release();
            syncRemote();
            return;
        }
        main.removeCallbacksAndMessages(null);
        cardId = null;
        lock();
        card.setValue(null);
        state.setValue(State.EMPTY);
    }

    @Override
    protected void onCleared() {
        main.removeCallbacksAndMessages(null);
        if (remote) life.release();
    }
}
