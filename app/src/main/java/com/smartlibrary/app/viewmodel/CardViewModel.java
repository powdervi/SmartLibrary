package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.CardRepository;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

import java.util.List;

public class CardViewModel extends BaseViewModel {
    private final CardRepository repo = RepositoryProvider.cards();
    public final MutableLiveData<Result<List<SmartCard>>> cards = new MutableLiveData<>();
    public final MutableLiveData<Result<SmartCard>> card = new MutableLiveData<>();
    private final MutableLiveData<Event<Result<Boolean>>> puk = new MutableLiveData<>();

    private final MutableLiveData<Event<Result<CardProtectedData>>> secured = new MutableLiveData<>();

    public LiveData<Event<Result<Boolean>>> pukResult() { return puk; }

    /** Kết quả đọc dữ liệu bảo vệ trên chip (sau khi chủ thẻ xác thực PIN). */
    public LiveData<Event<Result<CardProtectedData>>> securedResult() { return secured; }

    public void readProtected(String id, String pinToken) { action(secured, cb -> repo.readProtected(id, pinToken, cb)); }

    public void list(String q, String filter) { load(cards, cb -> repo.list(q, filter, cb)); }

    public void get(String id) { load(card, cb -> repo.get(id, cb)); }

    public void issue(String cardId, String readerId, String pin, String pukCode, int years, String photo) {
        write(cb -> repo.issue(cardId, readerId, pin, pukCode, years, photo, cb));
    }

    public void changePin(String id, String oldPin, String newPin) { write(cb -> repo.changePin(id, oldPin, newPin, cb)); }

    public void verifyPuk(String id, String code) { action(puk, cb -> repo.verifyPuk(id, code, cb)); }

    public void unblock(String id, String code, String newPin) { write(cb -> repo.unblock(id, code, newPin, cb)); }

    public void renew(String id, String puk, long newExpiry) { write(cb -> repo.renew(id, puk, newExpiry, cb)); }

    public void revoke(String id, String reason) { write(cb -> repo.revoke(id, reason, cb)); }

    public void updateProfile(String id, String token, String name, String fac, String cohort) {
        write(cb -> repo.updateProfile(id, token, name, fac, cohort, cb));
    }

    public void updatePhoto(String id, String token, String uri, int bytes) { write(cb -> repo.updatePhoto(id, token, uri, bytes, cb)); }
}
