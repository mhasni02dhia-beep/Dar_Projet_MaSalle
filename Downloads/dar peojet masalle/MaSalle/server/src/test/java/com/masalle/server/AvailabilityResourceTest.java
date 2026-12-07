package com.masalle.server;

import com.masalle.model.Room;
import com.masalle.server.rest.AvailabilityResource;
import com.masalle.server.service.Availability;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvailabilityResourceTest {

    @TempDir
    Path tempDir;

    @Test
    void checkAvailabilityReturnsRealServiceResultForSlot() {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle dispo", 30));
        AvailabilityResource resource = new AvailabilityResource(services.bookingService());

        Availability result = resource.check(room.getId(),
                "2030-05-03T09:00:00", "2030-05-03T10:00:00");

        assertEquals(room.getId(), result.roomId());
        assertEquals(room.getName(), result.roomName());
        assertEquals(room.getCapacity(), result.capacity());
        assertTrue(result.available(), result.message());
    }
}
