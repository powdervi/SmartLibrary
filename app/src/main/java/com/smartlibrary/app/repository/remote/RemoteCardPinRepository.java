package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.PinChange;
import com.smartlibrary.app.model.PinVerification;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.CardProfileResponse;
import com.smartlibrary.app.network.dto.ChangePinBody;
import com.smartlibrary.app.network.dto.ChangePinResponse;
import com.smartlibrary.app.network.dto.PinBody;
import com.smartlibrary.app.network.dto.VerifyPinResponse;
import com.smartlibrary.app.repository.CardPinRepository;
import com.smartlibrary.app.repository.RepoCallback;

/**
 * VERIFY_PIN / GET_INFO qua REST (M2 DRAFT §3–4, Backend 9c5f591). HTTP Basic do interceptor gắn như M1;
 * 401 → hết phiên đăng nhập ({@link RemoteCalls}). Android không gửi APDU.
 */
public final class RemoteCardPinRepository implements CardPinRepository, com.smartlibrary.app.repository.CardPinChangeRepository {
    private final ApiService api;
    private final RemoteCalls calls;

    public RemoteCardPinRepository(ApiService api, RemoteCalls calls) {
        this.api = api;
        this.calls = calls;
    }

    @Override
    public void verifyPin(String sessionId, char[] pin, RepoCallback<PinVerification> cb) {
        final PinBody body;
        try {
            body = new PinBody(pin);
        } catch (IllegalArgumentException e) {
            cb.onResult(Result.fail(Result.INVALID, "PIN gồm 4–6 chữ số."));
            return;
        } finally {
            java.util.Arrays.fill(pin, '\0');
        }
        calls.enqueueData(api.verifyCardPin(sessionId, body), RemoteCardPinRepository::toVerification, r -> {
            body.wipe();
            cb.onResult(r);
        });
    }

    @Override
    public void profile(String sessionId, RepoCallback<ProtectedProfile> cb) {
        calls.enqueueData(api.cardProfile(sessionId), RemoteCardPinRepository::toProfile, cb);
    }

    @Override
    public void changePin(String sessionId, char[] oldPin, char[] newPin, RepoCallback<PinChange> cb) {
        final ChangePinBody body;
        try {
            body = new ChangePinBody(oldPin, newPin);
        } catch (IllegalArgumentException e) {
            cb.onResult(Result.fail(Result.INVALID, "PIN gồm 4–6 chữ số."));
            return;
        } finally {
            java.util.Arrays.fill(oldPin, '\0');
            java.util.Arrays.fill(newPin, '\0');
        }
        calls.enqueueData(api.changeCardPin(sessionId, body), RemoteCardPinRepository::toPinChange, r -> {
            body.wipe();
            cb.onResult(r);
        });
    }

    static PinChange toPinChange(ChangePinResponse d) {
        if (!d.changed || d.cardUid == null) throw new IllegalStateException("changed=false");
        return new PinChange(d.cardUid, d.cardId, d.appletState, d.pinTriesLeft == null ? -1 : d.pinTriesLeft,
                d.pinVerified, d.changedAt);
    }

    static PinVerification toVerification(VerifyPinResponse d) {
        if (!d.verified) throw new IllegalStateException("verified=false");
        return new PinVerification(d.cardUid, d.appletState, d.pinTriesLeft == null ? -1 : d.pinTriesLeft, d.verifiedAt);
    }

    static ProtectedProfile toProfile(CardProfileResponse d) {
        if (d.studentCode == null || d.fullName == null) throw new IllegalStateException("profile incomplete");
        return new ProtectedProfile(d.cardUid, d.studentCode, d.fullName, d.birthDate, d.classDepartment, d.expiryDate, d.readAt);
    }
}
