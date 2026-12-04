package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardDataRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.Jpeg;
import com.smartlibrary.app.viewmodel.CardWriteFlow.State;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M3 FINAL — unit test thuần cho UNBLOCK / SET_INFO / SET_PHOTO / GET_PHOTO (repository giả, callback do test điều khiển).
 * Không có request thật, không thẻ. PUK/PIN là giá trị giả lập.
 */
public class CardWriteFlowsTest {
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    private static final String SID = "33333333-3333-4333-8333-333333333333";
    private static final String SID2 = "44444444-4444-4444-8444-444444444444";
    private static final String UID = "0A0B0C0D0E0F1011";

    static final class FakeData implements CardDataRepository {
        final List<String> calls = new ArrayList<>();
        final List<char[]> secrets = new ArrayList<>();
        final List<RepoCallback<CardWriteResult>> writes = new ArrayList<>();
        final List<RepoCallback<byte[]>> reads = new ArrayList<>();
        String lastUnblock;
        String[] lastProfile;
        byte[] lastPhoto;

        @Override public void unblock(String sid, char[] puk, char[] newPin, RepoCallback<CardWriteResult> cb) {
            calls.add("UNBLOCK " + sid);
            lastUnblock = new String(puk) + ">" + new String(newPin);
            secrets.add(puk);
            secrets.add(newPin);
            Arrays.fill(puk, '\0');
            Arrays.fill(newPin, '\0');
            writes.add(cb);
        }

        @Override public void updateProfile(String sid, String n, String d, String c, RepoCallback<CardWriteResult> cb) {
            calls.add("PROFILE " + sid);
            lastProfile = new String[]{n, d, c};
            writes.add(cb);
        }

        @Override public void writePhoto(String sid, byte[] jpeg, RepoCallback<CardWriteResult> cb) {
            calls.add("PHOTO_PUT " + sid);
            lastPhoto = jpeg.clone();
            writes.add(cb);
        }

        @Override public void readPhoto(String sid, RepoCallback<byte[]> cb) {
            calls.add("PHOTO_GET " + sid);
            reads.add(cb);
        }

        void answer(Result<CardWriteResult> r) { writes.get(writes.size() - 1).onResult(r); }
    }

    private CardSessionLifecycleTest.FakeRepo sessions;
    private CardSessionLifecycle life;
    private FakeData data;
    private final List<Result<?>> invalidated = new ArrayList<>();
    private boolean pinVerified;
    private final CardWriteFlow.PinSession pins = sid -> pinVerified;

    private static ChipStatus chip(String uid, String state, int pin, int puk, Long cardId) {
        return new ChipStatus(uid, state, pin, puk, "2026-12-04T09:00:00Z", cardId, 6L);
    }

    private static ChipStatus active() { return chip(UID, ChipStatus.ACTIVE, 3, 5, 2L); }

    private static <T> Result<T> http(int status, String code) { return Result.httpFail(status, code, code, null); }

    private static <T> Result<T> withDetail(int status, String code, String key, double v) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put(key, v);
        return Result.httpFail(status, code, code, null, -1, d);
    }

    private static CardWriteResult ok(int pin, int puk) { return new CardWriteResult(UID, 2L, "ACTIVE", pin, puk, false, -1, null, "t"); }

    static byte[] jpeg(int n) {
        byte[] b = new byte[n];
        Arrays.fill(b, (byte) 0x11);
        b[0] = (byte) 0xFF; b[1] = (byte) 0xD8; b[2] = (byte) 0xFF; b[n - 2] = (byte) 0xFF; b[n - 1] = (byte) 0xD9;
        return b;
    }

    @Before
    public void setUp() {
        sessions = new CardSessionLifecycleTest.FakeRepo();
        life = new CardSessionLifecycle(sessions);
        data = new FakeData();
        invalidated.clear();
        pinVerified = true;
    }

    private void connect(String sid, ChipStatus c) {
        assertTrue(life.open(READER));
        sessions.opens.get(sessions.opens.size() - 1).onResult(Result.ok(new CardSession(sid, READER, "CONNECTED", null, c)));
    }

    private <F extends CardWriteFlow> F listen(F f) {
        f.setListener(new CardWriteFlow.Listener() {
            @Override public void onChanged() {}

            @Override public void onSessionInvalid(Result<?> r) { invalidated.add(r); life.abandon(r); }
        });
        return f;
    }

    private int gets() {
        int n = 0;
        for (String c : sessions.calls) if (c.startsWith("GET ")) n++;
        return n;
    }

    private void answerStatus(ChipStatus c) { sessions.statuses.get(sessions.statuses.size() - 1).onResult(Result.ok(c)); }

    private UnblockFlow unblock(ChipStatus c) {
        connect(SID, c);
        return listen(new UnblockFlow(life, data));
    }

    private boolean submitUnblock(UnblockFlow f, String puk, String pin, String confirm) {
        return f.submit(puk.toCharArray(), pin.toCharArray(), confirm.toCharArray());
    }

    // ================= UNBLOCK =================

    @Test
    public void unblock_valid_oneGetThenExactlyOnePost_noOldPinNeeded() {
        pinVerified = false; // UNBLOCK không cần phiên PIN
        UnblockFlow f = unblock(chip(UID, ChipStatus.PIN_BLOCKED, 0, 5, 2L));
        assertEquals(State.EDITING, f.state());
        assertTrue(submitUnblock(f, "24681357", "9753", "9753"));
        assertEquals(State.CHECKING, f.state());
        answerStatus(chip(UID, ChipStatus.PIN_BLOCKED, 0, 5, 2L));
        assertEquals(State.SENDING, f.state());
        assertEquals(1, gets());
        assertEquals(Arrays.asList("UNBLOCK " + SID), data.calls);
        assertEquals("24681357>9753", data.lastUnblock);
        assertFalse(f.holdsSecretForTest());
        data.answer(Result.ok(ok(3, 5)));
        assertEquals(State.SUCCEEDED, f.state());
        assertEquals(3, f.pinTriesLeft());
        assertEquals(5, f.pukTriesLeft());
        assertFalse(f.canSubmit());
    }

    @Test
    public void unblock_alsoAllowedOnActiveCard_forForgottenPin() {
        UnblockFlow f = unblock(active());
        assertEquals(State.EDITING, f.state());
    }

    @Test
    public void unblock_invalidInput_zeroRequests() {
        UnblockFlow f = unblock(active());
        assertFalse(submitUnblock(f, "1234567", "9753", "9753"));
        assertEquals("PUK gồm đúng 8 chữ số", f.fieldErrors().get(UnblockFlow.F_PUK));
        assertFalse(submitUnblock(f, "1234567a", "9753", "9753"));
        assertFalse(submitUnblock(f, "24681357", "97", "97"));
        assertFalse(submitUnblock(f, "24681357", "9753", "9754"));
        assertEquals("Nhập lại PIN mới không khớp", f.fieldErrors().get(UnblockFlow.F_CONFIRM));
        assertEquals(0, gets());
        assertTrue(data.calls.isEmpty());
    }

    @Test
    public void unblock_callerArraysAndSecretsWiped() {
        UnblockFlow f = unblock(active());
        char[] k = "24681357".toCharArray(), p = "9753".toCharArray(), c = "9753".toCharArray();
        assertTrue(f.submit(k, p, c));
        for (char[] a : new char[][]{k, p, c}) for (char x : a) assertEquals('\0', x);
        assertTrue(f.holdsSecretForTest());
        answerStatus(active());
        assertFalse(f.holdsSecretForTest());
        for (char[] a : data.secrets) for (char x : a) assertEquals('\0', x);
    }

    @Test
    public void unblock_wrongPuk_showsPukTries_noRetry() {
        UnblockFlow f = unblock(active());
        submitUnblock(f, "24681357", "9753", "9753");
        answerStatus(active());
        data.answer(withDetail(422, "CARD_PUK_INCORRECT", "pukTriesLeft", 4));
        assertEquals(State.WRONG_SECRET, f.state());
        assertEquals(4, f.pukTriesLeft());
        assertTrue(f.message().contains("Còn 4/5 lần thử PUK"));
        assertEquals(1, data.writes.size());
        assertTrue(f.canSubmit()); // chỉ người dùng gửi lại
        assertTrue(invalidated.isEmpty());
    }

    @Test
    public void unblock_wrongPukLastTry_cardDestroyed() {
        UnblockFlow f = unblock(chip(UID, ChipStatus.PIN_BLOCKED, 0, 1, 2L));
        submitUnblock(f, "24681357", "9753", "9753");
        answerStatus(chip(UID, ChipStatus.PIN_BLOCKED, 0, 1, 2L));
        data.answer(withDetail(422, "CARD_PUK_INCORRECT", "pukTriesLeft", 0));
        assertEquals(State.CARD_INVALID, f.state());
        assertFalse(f.canSubmit());
    }

    @Test
    public void unblock_refusedOnDestroyedBlankOrNoPukTries() {
        connect(SID, chip(UID, ChipStatus.DESTROYED, 0, 0, 2L));
        assertEquals(State.CARD_INVALID, new UnblockFlow(life, data).state());
        life.release();
        connect(SID2, chip("0000000000000000", ChipStatus.BLANK, 3, 5, null));
        assertEquals(State.CARD_INVALID, new UnblockFlow(life, data).state());
        life.release();
        connect(SID, chip(UID, ChipStatus.ACTIVE, 3, 5, null));
        assertEquals(State.UNAVAILABLE, new UnblockFlow(life, data).state()); // chưa có CardID MySQL
        assertEquals(State.UNAVAILABLE, new UnblockFlow(life, null).state()); // cờ tắt
        assertEquals(0, gets());
    }

    @Test
    public void unblock_unknown_noRetry_sessionAbandoned() {
        UnblockFlow f = unblock(active());
        submitUnblock(f, "24681357", "9753", "9753");
        answerStatus(active());
        data.answer(http(502, "CARD_UNBLOCK_UNKNOWN"));
        assertEquals(State.UNKNOWN, f.state());
        assertFalse(submitUnblock(f, "24681357", "9753", "9753"));
        assertEquals(1, data.writes.size());
        assertEquals(1, invalidated.size());
        assertNull(life.session());
    }

    @Test
    public void unblock_networkTimeout_isUnknown_noRetry() {
        UnblockFlow f = unblock(active());
        submitUnblock(f, "24681357", "9753", "9753");
        answerStatus(active());
        data.answer(Result.fail(Result.NETWORK, "timeout"));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals(1, data.writes.size());
    }

    @Test
    public void unblock_doubleTap_oneSend() {
        UnblockFlow f = unblock(active());
        assertTrue(submitUnblock(f, "24681357", "9753", "9753"));
        assertFalse(submitUnblock(f, "24681357", "9753", "9753"));
        answerStatus(active());
        assertFalse(submitUnblock(f, "24681357", "9753", "9753"));
        assertEquals(1, gets());
        assertEquals(1, data.writes.size());
    }

    @Test
    public void unblock_sessionExpiredAtCheck_noWrite() {
        UnblockFlow f = unblock(active());
        submitUnblock(f, "24681357", "9753", "9753");
        sessions.statuses.get(0).onResult(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(State.SESSION_LOST, f.state());
        assertTrue(data.calls.isEmpty());
        assertFalse(f.holdsSecretForTest());
    }

    @Test
    public void unblock_differentCardAtCheck_noWrite() {
        UnblockFlow f = unblock(active());
        submitUnblock(f, "24681357", "9753", "9753");
        answerStatus(chip("FFEEDDCCBBAA0099", ChipStatus.ACTIVE, 3, 5, 9L));
        assertEquals(State.CARD_CHANGED, f.state());
        assertTrue(data.calls.isEmpty());
    }

    @Test
    public void unblock_cancelWhileChecking_wipes_neverSends() {
        UnblockFlow f = unblock(active());
        submitUnblock(f, "24681357", "9753", "9753");
        f.cancel();
        assertFalse(f.holdsSecretForTest());
        answerStatus(active());
        assertTrue(data.calls.isEmpty());
    }

    @Test
    public void gate_afterUnblock_requiresVerifyWithNewPin() {
        connect(SID, chip(UID, ChipStatus.PIN_BLOCKED, 0, 5, 2L));
        CardPinGateTest.FakeRepo r = new CardPinGateTest.FakeRepo();
        CardPinGate g = new CardPinGate(r);
        g.bind(SID, chip(UID, ChipStatus.PIN_BLOCKED, 0, 5, 2L));
        assertEquals(CardPinGate.Phase.BLOCKED, g.phase());
        assertFalse(g.afterUnblock(SID2, 3));
        assertTrue(g.afterUnblock(SID, 3));
        assertEquals(CardPinGate.Phase.LOCKED, g.phase());
        assertEquals(3, g.triesLeft());
        assertFalse(g.isVerifiedFor(SID));
        g.bind(SID, active());
        assertEquals(CardPinGate.Phase.LOCKED, g.phase());
        assertTrue(r.calls.isEmpty());
    }

    // ================= SET_INFO =================

    private static ProtectedProfile chipProfile() {
        return new ProtectedProfile(UID, "M2DEMO02", "Nguyen Van A", "2004-05-06", "CNTT K65", "2030-12-31", "t");
    }

    private ProfileWriteFlow profile() {
        connect(SID, active());
        return listen(new ProfileWriteFlow(life, data, pins, chipProfile()));
    }

    @Test
    public void profile_requiresPinSession_noRequest() {
        pinVerified = false;
        connect(SID, active());
        ProfileWriteFlow f = new ProfileWriteFlow(life, data, pins, null);
        assertEquals(State.NEEDS_PIN, f.state());
        assertFalse(f.submit("Tran Thi B", "2004-05-06", "CNTT"));
        assertEquals(0, gets());
    }

    @Test
    public void profile_valid_oneGetOnePatch_nfcTrimmed() {
        ProfileWriteFlow f = profile();
        assertTrue(f.submit("  Trần Thị B ", "2003-01-02", "KHMT K66"));
        answerStatus(active());
        assertEquals(Arrays.asList("PROFILE " + SID), data.calls);
        assertEquals("Trần Thị B", data.lastProfile[0]);
        assertEquals("2003-01-02", data.lastProfile[1]);
        data.answer(Result.ok(ok(3, 5)));
        assertEquals(State.SUCCEEDED, f.state());
    }

    @Test
    public void profile_byteLimits_dob_noChange_zeroRequests() {
        ProfileWriteFlow f = profile();
        // 17 ký tự "ễ" (3 byte) = 51 byte > 48 dù chỉ 17 ký tự
        String longName = new String(new char[17]).replace("\0", "ễ");
        assertFalse(f.submit(longName, "2004-05-06", "CNTT"));
        assertTrue(f.fieldErrors().get(ProfileWriteFlow.F_NAME).contains("51 byte"));
        String longClass = new String(new char[11]).replace("\0", "ộ"); // 33 byte
        assertFalse(f.submit("Tran B", "2004-05-06", longClass));
        assertNotNull(f.fieldErrors().get(ProfileWriteFlow.F_CLASS));
        assertFalse(f.submit("Tran B", "2004-02-30", "CNTT"));
        assertNotNull(f.fieldErrors().get(ProfileWriteFlow.F_DOB));
        assertFalse(f.submit("Tran B", "2999-01-01", "CNTT"));
        assertFalse(f.submit("", "2004-05-06", "CNTT"));
        assertFalse(f.submit("Nguyen Van A", "2004-05-06", "CNTT K65")); // không đổi
        assertEquals(0, gets());
        assertTrue(data.calls.isEmpty());
        // đúng 48 byte được chấp nhận
        assertTrue(ProfileWriteFlow.validate(new String(new char[16]).replace("\0", "ễ"), "2004-05-06", "").isEmpty());
    }

    @Test
    public void profile_backend422NotEncodable_fieldErrors() {
        ProfileWriteFlow f = profile();
        f.submit("Tran B", "2004-05-06", "CNTT");
        answerStatus(active());
        Map<String, String> fe = new LinkedHashMap<>();
        fe.put("fullName", "exceeds 48 bytes");
        fe.put("dateOfBirth", "out of range");
        data.answer(Result.httpFail(422, "CARD_PROFILE_NOT_ENCODABLE", "x", fe));
        assertEquals(State.REJECTED, f.state());
        assertEquals("exceeds 48 bytes", f.fieldErrors().get(ProfileWriteFlow.F_NAME));
        assertEquals("out of range", f.fieldErrors().get(ProfileWriteFlow.F_DOB));
        assertTrue(f.canSubmit());
    }

    @Test
    public void profile_pinNotVerified_fromBackend_needsPin() {
        ProfileWriteFlow f = profile();
        f.submit("Tran B", "2004-05-06", "CNTT");
        answerStatus(active());
        data.answer(http(409, "CARD_PIN_NOT_VERIFIED"));
        assertEquals(State.NEEDS_PIN, f.state());
        assertFalse(f.canSubmit());
    }

    @Test
    public void profile_pinSessionLostBeforeSend_noWrite() {
        ProfileWriteFlow f = profile();
        f.submit("Tran B", "2004-05-06", "CNTT");
        pinVerified = false; // ví dụ Eject/Insert lại giữa chừng
        answerStatus(active());
        assertEquals(State.NEEDS_PIN, f.state());
        assertTrue(data.calls.isEmpty());
    }

    @Test
    public void profile_unknown_noRetry() {
        ProfileWriteFlow f = profile();
        f.submit("Tran B", "2004-05-06", "CNTT");
        answerStatus(active());
        data.answer(http(502, "CARD_PROFILE_UPDATE_UNKNOWN"));
        assertEquals(State.UNKNOWN, f.state());
        assertFalse(f.submit("Tran B", "2004-05-06", "CNTT"));
        assertEquals(1, data.writes.size());
        assertEquals(1, invalidated.size());
    }

    @Test
    public void profile_verifyFailed_isUnknown_noRetry_sessionKept() {
        ProfileWriteFlow f = profile();
        f.submit("Tran B", "2004-05-06", "CNTT");
        answerStatus(active());
        data.answer(http(502, "CARD_WRITE_VERIFY_FAILED"));
        assertEquals(State.UNKNOWN, f.state());
        assertFalse(f.canSubmit());
        assertEquals(1, data.writes.size());
        assertTrue(invalidated.isEmpty()); // contract: phiên không bị đóng → đối soát bằng đọc lại
    }

    @Test
    public void writeUnknown_genericCode_allOps_noRetry() {
        PhotoWriteFlow f = photo();
        f.submit(jpeg(600));
        answerStatus(active());
        data.answer(http(502, "CARD_WRITE_UNKNOWN"));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals(1, invalidated.size());
        assertEquals(1, data.writes.size());
    }

    @Test
    public void photo_rejectedAtLaterBlock_chipPhotoNone_reported() {
        PhotoWriteFlow f = photo();
        f.submit(jpeg(1000));
        answerStatus(active());
        data.answer(withDetailStr(502, "CARD_COMMAND_REJECTED", "chipPhoto", "NONE"));
        assertEquals(State.REJECTED, f.state());
        assertTrue(f.message().contains("KHÔNG còn ảnh"));
        assertTrue(f.canSubmit()); // ghi lại chỉ khi người dùng bấm
        assertEquals(1, data.writes.size());
    }

    @Test
    public void photo_transportErrorAfterBlock0_chipPhotoNone_sessionLost() {
        PhotoWriteFlow f = photo();
        f.submit(jpeg(1000));
        answerStatus(active());
        data.answer(withDetailStr(409, "CARD_NOT_PRESENT", "chipPhoto", "NONE"));
        assertEquals(State.SESSION_LOST, f.state());
        assertTrue(f.message().contains("KHÔNG còn ảnh"));
        assertEquals(1, invalidated.size());
    }

    @Test
    public void photoRead_responseInvalid_failedButSessionKept() {
        connect(SID, active());
        PhotoReadFlow r = new PhotoReadFlow(life, data, pins);
        List<Result<?>> inv = new ArrayList<>();
        r.setListener(new CardWriteFlow.Listener() {
            @Override public void onChanged() {}

            @Override public void onSessionInvalid(Result<?> x) { inv.add(x); }
        });
        r.read();
        data.reads.get(0).onResult(http(502, "CARD_RESPONSE_INVALID"));
        assertEquals(PhotoReadFlow.State.FAILED, r.state());
        assertTrue(inv.isEmpty());
        assertTrue(r.read()); // đọc là thao tác an toàn, người dùng đọc lại được
    }

    private static <T> Result<T> withDetailStr(int status, String code, String key, String v) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put(key, v);
        return Result.httpFail(status, code, code, null, -1, d);
    }

    @Test
    public void profile_blockedCard_cannotOpen() {
        connect(SID, chip(UID, ChipStatus.PIN_BLOCKED, 0, 5, 2L));
        assertEquals(State.BLOCKED, new ProfileWriteFlow(life, data, pins, null).state());
    }

    // ================= SET_PHOTO / GET_PHOTO =================

    private PhotoWriteFlow photo() {
        connect(SID, active());
        return listen(new PhotoWriteFlow(life, data, pins));
    }

    @Test
    public void jpegBlocks_matchContract() {
        assertEquals(1, Jpeg.blocks(1));
        assertEquals(1, Jpeg.blocks(238));
        assertEquals(2, Jpeg.blocks(239));
        assertEquals(13, Jpeg.blocks(3072));
        assertTrue(Jpeg.fitsChip(jpeg(3072)));
        assertFalse(Jpeg.fitsChip(jpeg(3073)));
        assertFalse(Jpeg.fitsChip(new byte[]{1, 2, 3, 4}));
    }

    @Test
    public void photo_tooBigOrNotJpeg_zeroRequests() {
        PhotoWriteFlow f = photo();
        assertFalse(f.submit(jpeg(3073)));
        assertFalse(f.submit(new byte[100]));
        assertFalse(f.submit(null));
        assertEquals(0, gets());
        assertTrue(data.calls.isEmpty());
    }

    @Test
    public void photo_max3072_onePut_exactBytes() {
        PhotoWriteFlow f = photo();
        byte[] j = jpeg(3072);
        assertTrue(f.submit(j));
        answerStatus(active());
        assertEquals(Arrays.asList("PHOTO_PUT " + SID), data.calls);
        assertTrue(Arrays.equals(j, data.lastPhoto));
        data.answer(Result.ok(ok(3, 5)));
        assertEquals(State.SUCCEEDED, f.state());
        assertTrue(Arrays.equals(j, f.written()));
    }

    @Test
    public void photo_incomplete_manualRewriteOnly() {
        PhotoWriteFlow f = photo();
        f.submit(jpeg(500));
        answerStatus(active());
        data.answer(http(502, "CARD_PHOTO_INCOMPLETE"));
        assertEquals(State.REJECTED, f.state());
        assertEquals(1, data.writes.size()); // không tự ghi lại
        assertTrue(f.canSubmit());
        assertTrue(f.submit(jpeg(500))); // chỉ khi người dùng bấm lại
        answerStatus(active());
        assertEquals(2, data.writes.size());
    }

    @Test
    public void photo_unknownOrConnectionDrop_noRetry() {
        PhotoWriteFlow f = photo();
        f.submit(jpeg(500));
        answerStatus(active());
        data.answer(Result.fail(Result.NETWORK, "drop"));
        assertEquals(State.UNKNOWN, f.state());
        assertFalse(f.submit(jpeg(500)));
        assertEquals(1, data.writes.size());
        assertNull(f.written());
    }

    @Test
    public void photo_requiresPin() {
        pinVerified = false;
        connect(SID, active());
        assertEquals(State.NEEDS_PIN, new PhotoWriteFlow(life, data, pins).state());
    }

    @Test
    public void photoRead_loaded_matches_empty_needsPin_oneAtATime() {
        connect(SID, active());
        PhotoReadFlow r = new PhotoReadFlow(life, data, pins);
        byte[] j = jpeg(800);
        assertTrue(r.read());
        assertFalse(r.read()); // đang đọc
        data.reads.get(0).onResult(Result.ok(j));
        assertEquals(PhotoReadFlow.State.LOADED, r.state());
        assertTrue(r.matches(j));
        assertFalse(r.matches(jpeg(801)));
        assertTrue(r.read());
        data.reads.get(1).onResult(http(404, "CARD_PHOTO_NOT_FOUND"));
        assertEquals(PhotoReadFlow.State.EMPTY, r.state());
        assertNull(r.photo());
        pinVerified = false;
        assertFalse(r.read());
        assertEquals(PhotoReadFlow.State.NEEDS_PIN, r.state());
        assertEquals(2, data.reads.size());
    }

    @Test
    public void photoRead_badPayload_notShown_sessionLost_abandons() {
        connect(SID, active());
        PhotoReadFlow r = new PhotoReadFlow(life, data, pins);
        List<Result<?>> inv = new ArrayList<>();
        r.setListener(new CardWriteFlow.Listener() {
            @Override public void onChanged() {}

            @Override public void onSessionInvalid(Result<?> x) { inv.add(x); }
        });
        r.read();
        data.reads.get(0).onResult(Result.fail(Result.BAD_RESPONSE, "x"));
        assertEquals(PhotoReadFlow.State.FAILED, r.state());
        assertNull(r.photo());
        r.read();
        data.reads.get(1).onResult(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(PhotoReadFlow.State.SESSION_LOST, r.state());
        assertEquals(1, inv.size());
        r.clear();
        assertNull(r.photo());
    }
}
