package com.smartlibrary.app.model;

import java.util.ArrayList;
import java.util.List;

/** Một trường hợp cần đối soát giữa dữ liệu trên chip và nhật ký Backend. */
public class ReconIssue {
    public enum Kind { COUNTER_MISMATCH, UNKNOWN_RESULT }

    public enum Status {
        OPEN("Cần đối soát"),
        STILL_MISMATCH("Vẫn chênh lệch"),
        CONFIRMED("Đã xác minh"),
        INVESTIGATING("Cần điều tra");

        public final String label;

        Status(String label) { this.label = label; }
    }

    public String id;
    public Kind kind;
    public Status status = Status.OPEN;
    public String cardId;
    public String cardNo;
    public String readerName;
    public String txId;
    public TxType txType;
    public int journalCounter;
    /** -1 = chưa đọc được từ thẻ. */
    public int cardCounter = -1;
    public long journalBalance;
    public long cardBalance = -1;
    public long detectedAt;
    public long lastCheckedAt;
    public int checks;
    public String resolution;
    public List<String> timeline = new ArrayList<>();

    public ReconIssue copy() {
        ReconIssue r = new ReconIssue();
        r.id = id; r.kind = kind; r.status = status; r.cardId = cardId; r.cardNo = cardNo; r.readerName = readerName;
        r.txId = txId; r.txType = txType; r.journalCounter = journalCounter; r.cardCounter = cardCounter;
        r.journalBalance = journalBalance; r.cardBalance = cardBalance; r.detectedAt = detectedAt;
        r.lastCheckedAt = lastCheckedAt; r.checks = checks; r.resolution = resolution;
        r.timeline = new ArrayList<>(timeline);
        return r;
    }
}
