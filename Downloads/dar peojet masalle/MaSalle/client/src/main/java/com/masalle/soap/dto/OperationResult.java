package com.masalle.soap.dto;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlType;

/**
 * Reponse JAXB de l'operation SOAP cancelBooking.
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "OperationResult", propOrder = {"success", "bookingId", "status", "message"})
public class OperationResult {
    private boolean success;
    private Long bookingId;
    private String status;
    private String message;

    public OperationResult() {
    }

    public OperationResult(boolean success, Long bookingId, String status, String message) {
        this.success = success;
        this.bookingId = bookingId;
        this.status = status;
        this.message = message;
    }

    public static OperationResult failure(String message) {
        return new OperationResult(false, null, null, message);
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

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
