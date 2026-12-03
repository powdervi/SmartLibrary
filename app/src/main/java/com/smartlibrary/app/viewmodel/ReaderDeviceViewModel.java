package com.smartlibrary.app.viewmodel;

import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

/**
 * Đầu đọc thẻ ảo (dùng chung toàn Activity). Đây chỉ là mô phỏng: việc "đọc thẻ"
 * thực chất là yêu cầu REST để Backend đọc thẻ qua CardGateway.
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

    public LiveData<State> state() { return state; }

    public LiveData<SmartCard> card() { return card; }

    public LiveData<String> error() { return error; }

    public LiveData<CardProtectedData> secured() { return secured; }

    public LiveData<Boolean> reading() { return reading; }

    public LiveData<Event<String>> readError() { return readError; }

    /** Sau khi PIN đúng: Backend đọc dữ liệu bảo vệ qua CardGateway (mã phiên bị tiêu thụ). */
    public void readProtected(String token) {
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

    public String connectedCardId() { return state.getValue() == State.CONNECTED ? cardId : null; }

    public SmartCard connectedCard() { return state.getValue() == State.CONNECTED ? card.getValue() : null; }

    /** Đặt thẻ → cắm vào khe → Backend kết nối → kết quả. */
    public void insert(SmartCard c) {
        main.removeCallbacksAndMessages(null);
        cardId = c.id;
        lock();
        card.setValue(c);
        state.setValue(State.PLACING);
        main.postDelayed(() -> state.setValue(State.INSERTING), 380);
        main.postDelayed(this::connect, 1050);
    }

    public void retry() { connect(); }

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
        main.removeCallbacksAndMessages(null);
        lock();
        state.setValue(State.REMOVING);
        main.postDelayed(() -> { cardId = null; state.setValue(State.REMOVED); }, 650);
    }

    public void reset() {
        main.removeCallbacksAndMessages(null);
        cardId = null;
        lock();
        card.setValue(null);
        state.setValue(State.EMPTY);
    }

    @Override
    protected void onCleared() { main.removeCallbacksAndMessages(null); }
}
