package com.masalle.server.rest;

import com.masalle.dto.HealthResponse;
import com.masalle.server.config.DatabaseManager;
import com.masalle.util.DateTimeUtil;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * GET /api/health : sonde simple utilisee par le tableau de bord JavaFX.
 */
@Path("/health")
@Produces(MediaType.APPLICATION_JSON)
public class HealthResource {
    private final DatabaseManager databaseManager;

    @jakarta.inject.Inject
    public HealthResource(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    @GET
    public Response health() {
        String database;
        String status;
        try (Connection connection = databaseManager.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT 1")) {
            rs.next();
            status = "UP";
            database = "SQLite OK - " + databaseManager.getDatabasePath().getFileName();
        } catch (Exception ex) {
            status = "DOWN";
            database = "Erreur SQLite : " + ex.getMessage();
        }
        HealthResponse response = new HealthResponse(status, "MaSalle REST", database, DateTimeUtil.now());
        return Response.status("UP".equals(status) ? Response.Status.OK : Response.Status.INTERNAL_SERVER_ERROR)
                .entity(response)
                .build();
    }
}
