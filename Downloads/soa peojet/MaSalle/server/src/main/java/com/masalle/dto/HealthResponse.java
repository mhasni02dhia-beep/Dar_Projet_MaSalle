package com.masalle.dto;

/**
 * Reponse de GET /api/health, utilisee par le tableau de bord JavaFX pour
 * verifier que le service REST et la base SQLite sont operationnels.
 */
public class HealthResponse {
    private String status;
    private String service;
    private String database;
    private String time;

    public HealthResponse() {
    }

    public HealthResponse(String status, String service, String database, String time) {
        this.status = status;
        this.service = service;
        this.database = database;
        this.time = time;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getService() {
        return service;
    }

    public void setService(String service) {
        this.service = service;
    }

    public String getDatabase() {
        return database;
    }

    public void setDatabase(String database) {
        this.database = database;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }
}
