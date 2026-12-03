package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.CardRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

public class MockCardRepository implements CardRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void list(String q, String f, RepoCallback<List<SmartCard>> cb) { MockExecutor.read(() -> be.listCards(q, f), cb); }

    @Override public void get(String id, RepoCallback<SmartCard> cb) { MockExecutor.read(() -> be.getCard(id), cb); }

    @Override public void ofReader(String readerId, RepoCallback<SmartCard> cb) { MockExecutor.read(() -> be.cardOfReader(readerId), cb); }

    @Override public void readInserted(String id, RepoCallback<SmartCard> cb) { MockExecutor.write(() -> be.readInsertedCard(id), cb); }

    @Override public void verifyPin(String id, String pin, RepoCallback<String> cb) { MockExecutor.quick(() -> be.verifyPin(id, pin), cb); }

    @Override
    public void issue(String cardId, String readerId, String pin, String puk, int years, String photo, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.issueCard(cardId, readerId, pin, puk, years, photo), cb);
    }

    @Override
    public void changePin(String id, String oldPin, String newPin, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.changePin(id, oldPin, newPin), cb);
    }

    @Override public void verifyPuk(String id, String puk, RepoCallback<Boolean> cb) { MockExecutor.quick(() -> be.verifyPuk(id, puk), cb); }

    @Override
    public void unblock(String id, String puk, String newPin, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.unblockPin(id, puk, newPin), cb);
    }

    @Override
    public void renew(String id, String puk, long newExpiry, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.renewCard(id, puk, newExpiry), cb);
    }

    @Override public void revoke(String id, String reason, RepoCallback<LibraryTransaction> cb) { MockExecutor.write(() -> be.revokeCard(id, reason), cb); }

    @Override
    public void updateProfile(String id, String token, String name, String fac, String cohort, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.updateProfile(id, token, name, fac, cohort), cb);
    }

    @Override
    public void updatePhoto(String id, String token, String uri, int bytes, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.updatePhoto(id, token, uri, bytes), cb);
    }

    @Override
    public void readProtected(String id, String token, RepoCallback<CardProtectedData> cb) {
        MockExecutor.write(() -> be.readProtectedData(id, token), cb);
    }
}
