package com.smartlibrary.app.repository.remote;

import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.CardWriteResponse;
import com.smartlibrary.app.network.dto.OneShotBody;
import com.smartlibrary.app.repository.CardDataRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.Jpeg;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import okio.ByteString;

/**
 * REST M3 FINAL trên Card Session (Master Spec §5.3). Mỗi lệnh ghi: đúng MỘT request, body one-shot (OkHttp không tự
 * gửi lại), ghi đè body sau phản hồi. Không log. DTO là đề xuất tới khi Backend công bố {@code REST_API_CONTRACT_M3.md}.
 */
public final class RemoteCardDataRepository implements CardDataRepository {
    private final ApiService api;
    private final RemoteCalls calls;

    public RemoteCardDataRepository(ApiService api, RemoteCalls calls) {
        this.api = api;
        this.calls = calls;
    }

    @Override
    public void unblock(String sessionId, char[] puk, char[] newPin, RepoCallback<CardWriteResult> cb) {
        final OneShotBody body;
        try {
            body = OneShotBody.unblock(puk, newPin);
        } catch (IllegalArgumentException e) {
            cb.onResult(Result.fail(Result.INVALID, "PUK gồm 8 chữ số, PIN mới gồm 4–6 chữ số."));
            return;
        } finally {
            Arrays.fill(puk, '\0');
            Arrays.fill(newPin, '\0');
        }
        calls.enqueueData(api.unblockCard(sessionId, body), RemoteCardDataRepository::toResult, r -> { body.wipe(); cb.onResult(r); });
    }

    @Override
    public void updateProfile(String sessionId, String fullName, String birthDate, String classDepartment,
                              RepoCallback<CardWriteResult> cb) {
        OneShotBody body = OneShotBody.profile(fullName, birthDate, classDepartment);
        calls.enqueueData(api.updateCardProfile(sessionId, body), RemoteCardDataRepository::toResult, r -> { body.wipe(); cb.onResult(r); });
    }

    @Override
    public void writePhoto(String sessionId, byte[] jpeg, RepoCallback<CardWriteResult> cb) {
        if (!Jpeg.fitsChip(jpeg)) {
            cb.onResult(Result.fail(Result.INVALID, "Ảnh phải là JPEG 1–" + Jpeg.MAX_CHIP_BYTES + " byte."));
            return;
        }
        OneShotBody body = OneShotBody.jpeg(jpeg);
        calls.enqueueData(api.writeCardPhoto(sessionId, body), RemoteCardDataRepository::toResult, r -> { body.wipe(); cb.onResult(r); });
    }

    @Override
    public void readPhoto(String sessionId, RepoCallback<byte[]> cb) {
        calls.enqueueBytes(api.readCardPhoto(sessionId), RemoteCardDataRepository::toPhoto, cb);
    }

    static CardWriteResult toResult(CardWriteResponse d) {
        com.smartlibrary.app.network.dto.CardProfileResponse p = d.profile;
        ProtectedProfile prof = p == null || p.fullName == null ? null
                : new ProtectedProfile(p.cardUid, p.studentCode, p.fullName, p.birthDate, p.classDepartment, p.expiryDate, p.readAt);
        String uid = d.cardUid != null ? d.cardUid : p == null ? null : p.cardUid;
        String at = d.unblockedAt != null ? d.unblockedAt : d.storedAt != null ? d.storedAt : p == null ? null : p.readAt;
        return new CardWriteResult(uid, d.cardId, d.appletState, d.pinTriesLeft == null ? -1 : d.pinTriesLeft,
                d.pukTriesLeft == null ? -1 : d.pukTriesLeft, Boolean.TRUE.equals(d.pinVerified),
                d.sizeBytes == null ? -1 : d.sizeBytes, prof, at, d.verified, d.mysqlSynced, d.operationId);
    }

    /**
     * Contract M3 §5: 200 = bytes {@code image/jpeg} (không envelope), header {@code X-Photo-Sha256}. Vẫn nhận JSON base64
     * dự phòng. Chỉ chấp nhận JPEG hợp lệ ≤ 3072 B và (nếu có header) SHA-256 khớp; sai → BAD_RESPONSE (không hiển thị).
     */
    @Nullable
    static byte[] toPhoto(@Nullable String contentType, @Nullable String sha256Hex, byte[] body) {
        byte[] jpeg = body;
        if (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("json")) {
            JsonElement root = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            JsonObject data = root.isJsonObject() && root.getAsJsonObject().has("data") && root.getAsJsonObject().get("data").isJsonObject()
                    ? root.getAsJsonObject().getAsJsonObject("data") : null;
            String b64 = null;
            if (data != null) {
                for (String k : new String[]{"imageBase64", "jpegBase64", "photoBase64", "base64"}) {
                    if (data.has(k) && data.get(k).isJsonPrimitive()) { b64 = data.get(k).getAsString(); break; }
                }
            }
            ByteString decoded = b64 == null ? null : ByteString.decodeBase64(b64);
            jpeg = decoded == null ? null : decoded.toByteArray();
        }
        if (!Jpeg.fitsChip(jpeg)) return null;
        if (sha256Hex != null && !sha256Hex.isEmpty() && !ByteString.of(jpeg).sha256().hex().equalsIgnoreCase(sha256Hex.trim())) return null;
        return jpeg;
    }
}
