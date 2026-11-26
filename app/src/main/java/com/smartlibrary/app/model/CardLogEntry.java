package com.smartlibrary.app.model;

/** Một bản ghi lịch sử lưu trên chip (tối đa 30 bản ghi gần nhất). */
public class CardLogEntry {
    public int counter;
    public TxType type;
    public long amount;
    public long time;
    public String txId;

    public CardLogEntry(int counter, TxType type, long amount, long time, String txId) {
        this.counter = counter; this.type = type; this.amount = amount; this.time = time; this.txId = txId;
    }
}
