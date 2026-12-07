package com.masalle.dto;

/**
 * Reponse de GET /api/notifications/unread-count.
 */
public class UnreadCountResponse {
    private long unread;

    public UnreadCountResponse() {
    }

    public UnreadCountResponse(long unread) {
        this.unread = unread;
    }

    public long getUnread() {
        return unread;
    }

    public void setUnread(long unread) {
        this.unread = unread;
    }
}
