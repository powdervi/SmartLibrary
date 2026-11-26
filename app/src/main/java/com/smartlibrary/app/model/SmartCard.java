package com.smartlibrary.app.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Trạng thái thẻ như Backend trả về sau khi CardGateway đọc thẻ.
 * Mã băm PIN/PUK chỉ tồn tại trong kho demo, không bao giờ được sao chép ra UI.
 */
public class SmartCard {
    public String id;
    public String cardNo;
    public String readerId;
    public CardStatus status;
    public String holderName;
    public String studentCode;
    public String faculty;
    public String cohort;
    public long issuedAt;
    public long expiresAt;
    public long balance;
    public long debt;
    /** Bộ đếm giao dịch trên chip. */
    public int counter;
    /** Bộ đếm Backend đang kỳ vọng theo nhật ký. */
    public int journalCounter;
    public int pinTriesLeft = 3;
    public int pukTriesLeft = 5;
    public boolean pukUsed;
    public String photoUri;
    public String revokeReason;
    public long lastSyncAt;
    /** Demo: mô phỏng thẻ không phản hồi khi cắm vào đầu đọc. */
    public boolean simulateNoResponse;
    public List<CardLogEntry> history = new ArrayList<>();
    public List<String> borrowedCopies = new ArrayList<>();

    // Chỉ dùng trong kho demo
    public transient String pinHash;
    public transient String pukHash;

    public boolean hasMismatch() { return counter != journalCounter; }

    public String initials() {
        if (holderName == null || holderName.isEmpty()) return "—";
        String[] p = holderName.trim().split("\\s+");
        if (p.length == 1) return p[0].substring(0, 1);
        return (p[p.length - 2].substring(0, 1) + p[p.length - 1].substring(0, 1)).toUpperCase();
    }

    public SmartCard copy() {
        SmartCard c = new SmartCard();
        c.id = id; c.cardNo = cardNo; c.readerId = readerId; c.status = status; c.holderName = holderName;
        c.studentCode = studentCode; c.faculty = faculty; c.cohort = cohort; c.issuedAt = issuedAt;
        c.expiresAt = expiresAt; c.balance = balance; c.debt = debt; c.counter = counter;
        c.journalCounter = journalCounter; c.pinTriesLeft = pinTriesLeft; c.pukTriesLeft = pukTriesLeft;
        c.pukUsed = pukUsed; c.photoUri = photoUri; c.revokeReason = revokeReason; c.lastSyncAt = lastSyncAt;
        c.simulateNoResponse = simulateNoResponse;
        c.history = new ArrayList<>(history);
        c.borrowedCopies = new ArrayList<>(borrowedCopies);
        return c;
    }
}
