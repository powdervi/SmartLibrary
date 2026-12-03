package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.IssueBody;
import com.smartlibrary.app.network.dto.IssueCardResponse;
import com.smartlibrary.app.network.dto.ReconcileIssueRequest;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.repository.RepoCallback;

/**
 * ISSUE_CARD + reconcile qua REST (M2 v1.0 APPROVED §1–2, Backend 6ca55a2). HTTP Basic như M1; 401 → hết phiên
 * đăng nhập ({@link RemoteCalls}). Android không gửi APDU, không gửi CardID/policy.
 */
public final class RemoteCardIssueRepository implements CardIssueRepository {
    private final ApiService api;
    private final RemoteCalls calls;

    public RemoteCardIssueRepository(ApiService api, RemoteCalls calls) {
        this.api = api;
        this.calls = calls;
    }

    @Override
    public void issue(String idempotencyKey, String sessionId, long studentId, char[] pin, char[] puk, String expiresOn,
                      RepoCallback<IssuedCard> cb) {
        final IssueBody body;
        try {
            body = new IssueBody(idempotencyKey, sessionId, studentId, pin, puk, expiresOn);
        } catch (IllegalArgumentException e) {
            cb.onResult(Result.fail(Result.INVALID, "PIN gồm 4–6 chữ số, PUK gồm 8 chữ số."));
            return;
        }
        calls.enqueueData(api.issueCard(body), RemoteCardIssueRepository::toIssued, r -> {
            body.wipe();
            cb.onResult(r);
        });
    }

    @Override
    public void reconcile(long operationId, String sessionId, RepoCallback<IssuedCard> cb) {
        calls.enqueueData(api.reconcileIssue(operationId, new ReconcileIssueRequest(sessionId)),
                RemoteCardIssueRepository::toIssued, cb);
    }

    static IssuedCard toIssued(IssueCardResponse d) {
        if (d.operationId == null || d.cardId == null || d.cardUid == null || d.studentId == null
                || d.operationStatus == null || d.issuanceStatus == null) {
            throw new IllegalStateException("issue response incomplete");
        }
        ChipStatus chip = d.chip == null ? null : new ChipStatus(d.cardUid, d.chip.appletState,
                d.chip.pinTriesLeft == null ? -1 : d.chip.pinTriesLeft,
                d.chip.pukTriesLeft == null ? -1 : d.chip.pukTriesLeft, d.chip.readAt, d.cardId, d.studentId);
        return new IssuedCard(d.operationId, d.operationStatus, d.cardId, d.cardUid, d.studentId, d.issuanceStatus,
                d.managementStatus, d.expiresOn, d.issuedAt, d.replayed, chip);
    }
}
