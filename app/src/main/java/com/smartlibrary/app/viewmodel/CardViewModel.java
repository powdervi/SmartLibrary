package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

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

    public LiveData<Event<Result<Boolean>>> pukResult() { return puk; }

    public void list(String q, String filter) { load(cards, cb -> repo.list(q, filter, cb)); }

    public void get(String id) { load(card, cb -> repo.get(id, cb)); }

    public void issue(String cardId, String readerId, String pin, String pukCode, int years, String photo) {
        write(cb -> repo.issue(cardId, readerId, pin, pukCode, years, photo, cb));
    }

    public void changePin(String id, String oldPin, String newPin) { write(cb -> repo.changePin(id, oldPin, newPin, cb)); }

    public void verifyPuk(String id, String code) { action(puk, cb -> repo.verifyPuk(id, code, cb)); }

    public void unblock(String id, String code, String newPin) { write(cb -> repo.unblock(id, code, newPin, cb)); }

    public void renew(String id, String puk, int months) { write(cb -> repo.renew(id, puk, months, cb)); }

    public void revoke(String id, String reason) { write(cb -> repo.revoke(id, reason, cb)); }

    public void updateProfile(String id, String token, String name, String fac, String cohort) {
        write(cb -> repo.updateProfile(id, token, name, fac, cohort, cb));
    }

    public void updatePhoto(String id, String token, String uri) { write(cb -> repo.updatePhoto(id, token, uri, cb)); }
}
