package com.masalle.dto;

/**
 * Corps JSON optionnel des decisions d'une demande de reservation.
 */
public class DecisionRequest {
    private String comment;

    public DecisionRequest() {
    }

    public DecisionRequest(String comment) {
        this.comment = comment;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }
}
