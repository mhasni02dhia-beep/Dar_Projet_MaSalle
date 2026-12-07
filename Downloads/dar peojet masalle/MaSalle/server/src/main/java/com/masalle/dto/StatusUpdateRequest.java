package com.masalle.dto;

import com.masalle.model.BookingStatus;

/**
 * Corps JSON de PATCH /api/admin/bookings/{id}/status.
 */
public class StatusUpdateRequest {
    private BookingStatus status;
    private String comment;

    public StatusUpdateRequest() {
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }
}
