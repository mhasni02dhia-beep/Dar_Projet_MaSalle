package com.masalle.dto;

import java.io.Serial;
import java.io.Serializable;

/**
 * Corps JSON attendu par POST /api/bookings.
 * Les dates sont des chaines ISO-8601 locales, par exemple 2026-12-10T09:00.
 */
public class BookingRequest implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private Long roomId;
    private String title;
    private String organizer;
    private Integer participants;
    private String startDateTime;
    private String endDateTime;

    public BookingRequest() {
    }

    public BookingRequest(Long roomId, String title, String organizer, Integer participants,
                          String startDateTime, String endDateTime) {
        this.roomId = roomId;
        this.title = title;
        this.organizer = organizer;
        this.participants = participants;
        this.startDateTime = startDateTime;
        this.endDateTime = endDateTime;
    }

    public Long getRoomId() {
        return roomId;
    }

    public void setRoomId(Long roomId) {
        this.roomId = roomId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getOrganizer() {
        return organizer;
    }

    public void setOrganizer(String organizer) {
        this.organizer = organizer;
    }

    public Integer getParticipants() {
        return participants;
    }

    public void setParticipants(Integer participants) {
        this.participants = participants;
    }

    public String getStartDateTime() {
        return startDateTime;
    }

    public void setStartDateTime(String startDateTime) {
        this.startDateTime = startDateTime;
    }

    public String getEndDateTime() {
        return endDateTime;
    }

    public void setEndDateTime(String endDateTime) {
        this.endDateTime = endDateTime;
    }
}
