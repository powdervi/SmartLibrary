package com.smartlibrary.app.network.dto;

/**
 * Phản hồi 200 của lệnh ghi chip M3 — Backend {@code REST_API_CONTRACT_M3.md} (m3-final @ 4b93eb8):
 * <ul>
 *   <li>UNBLOCK §2: {@code {unblocked, operationId, cardUid, cardId, appletState?, pinTriesLeft?, pukTriesLeft?,
 *       pinVerified=false, unblockedAt}}</li>
 *   <li>SET_INFO §3: {@code {updated, operationId, cardId, verified, mysqlSynced, profile{…CardProfileResponse}}}</li>
 *   <li>SET_PHOTO §4: {@code {stored, operationId, cardUid, cardId, sizeBytes, blocks, sha256, verified, storedAt}}</li>
 * </ul>
 * Mọi trường đọc dạng tuỳ chọn. Không chứa PIN/PUK.
 */
public class CardWriteResponse {
    public Long operationId;
    public String cardUid;
    public Long cardId;
    public String appletState;
    public Integer pinTriesLeft;
    public Integer pukTriesLeft;
    public Boolean pinVerified;
    public String unblockedAt;
    // SET_INFO
    public Boolean verified;
    public Boolean mysqlSynced;
    public CardProfileResponse profile;
    // SET_PHOTO
    public Integer sizeBytes;
    public Integer blocks;
    public String sha256;
    public String storedAt;

    @Override
    public String toString() { return "CardWriteResponse[REDACTED]"; }
}
