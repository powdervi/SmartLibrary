package com.smartlibrary.app.model;

/** Thông báo cho thủ thư. */
public class Notice {
    public String id;
    public String title;
    public String body;
    public long time;
    public boolean read;
    /** warning | error | info */
    public String level;
    public String targetCardId;
    public String targetIssueId;

    public Notice copy() {
        Notice n = new Notice();
        n.id = id; n.title = title; n.body = body; n.time = time; n.read = read; n.level = level;
        n.targetCardId = targetCardId; n.targetIssueId = targetIssueId;
        return n;
    }
}
