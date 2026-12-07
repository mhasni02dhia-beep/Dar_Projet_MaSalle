package com.masalle.soap.dto;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlType;

/**
 * Reponse JAXB de l'operation SOAP bookRoom.
 * Un echec metier (conflit, capacite) est decrit par success=false et message,
 * ce qui permet a SoapUI de tester facilement les regles metier.
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "BookingResult", propOrder = {
        "success", "bookingId", "status", "roomId", "roomName", "title", "organizer",
        "participants", "startDateTime", "endDateTime", "message"
})
public class BookingResult {
    private boolean success;
    private Long bookingId;
    private String status;
    private Long roomId;
    private String roomName;
    private String title;
    private String organizer;
    private Integer participants;
    private String startDateTime;
    private String endDateTime;
    private String message;

    public BookingResult() {
    }

    public static BookingResult failure(String message) {
        BookingResult result = new BookingResult();
        result.setSuccess(false);
        result.setMessage(message);
        return result;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getRoomId() {
        return roomId;
    }

    public void setRoomId(Long roomId) {
        this.roomId = roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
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

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
