package com.masalle.client;

import com.masalle.dto.BookingRequest;
import com.masalle.dto.RoomRequest;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.dao.BookingDao;
import com.masalle.server.dao.RoomDao;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.RoomService;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Services de test isoles pour le module client. Cette copie evite de dependre
 * du test-jar du module server, ce qui rend `mvn test` fiable dans tous les ordres
 * de construction Maven.
 */
public record ClientTestSupport(DatabaseManager databaseManager, RoomDao roomDao, BookingDao bookingDao,
                                RoomService roomService, BookingService bookingService) {

    public static ClientTestSupport create(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de creer le dossier de test", ex);
        }
        DatabaseManager databaseManager = new DatabaseManager(directory.resolve("masalle.db"));
        databaseManager.initialize();
        RoomDao roomDao = new RoomDao(databaseManager);
        BookingDao bookingDao = new BookingDao(databaseManager);
        return new ClientTestSupport(databaseManager, roomDao, bookingDao,
                new RoomService(roomDao, bookingDao),
                new BookingService(databaseManager, roomDao, bookingDao));
    }

    public static RoomRequest roomRequest(String name, int capacity) {
        RoomRequest request = new RoomRequest();
        request.setName(name);
        request.setRoomType(RoomType.MEETING_ROOM);
        request.setLocation("Batiment test - salle " + name);
        request.setEquipment("Tableau, ecran");
        request.setStatus(RoomStatus.AVAILABLE);
        request.setCapacity(capacity);
        return request;
    }

    public static BookingRequest bookingRequest(long roomId, String title,
                                                String start, String end, int participants) {
        return new BookingRequest(roomId, title, "Organisateur test", participants, start, end);
    }

    public static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        } catch (IOException ex) {
            throw new IllegalStateException("Aucun port libre", ex);
        }
    }
}
