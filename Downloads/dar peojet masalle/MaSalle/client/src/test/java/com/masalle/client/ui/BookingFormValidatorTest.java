package com.masalle.client.ui;

import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests unitaires du validateur JavaFX, sans demarrer l'interface graphique.
 */
class BookingFormValidatorTest {
    private final Room room = new Room(1L, "Salle test", RoomType.MEETING_ROOM,
            "Batiment A", "Ecran", RoomStatus.AVAILABLE, 20);
    private final LocalDate date = LocalDate.of(2030, 1, 10);

    @Test
    void validFormHasNoError() {
        List<String> errors = BookingFormValidator.validate(room, "Cours SOA", "Pr Martin", 15,
                date, "09:00", date, "11:00");
        assertTrue(errors.isEmpty(), () -> String.join("\n", errors));
        assertEquals("2030-01-10T09:00:00", BookingFormValidator.toIso(date, "09:00"));
    }

    @Test
    void missingRoomTitleOrganizerAndParticipantsAreRejected() {
        List<String> errors = BookingFormValidator.validate(null, " ", "", null,
                date, "09:00", date, "10:00");
        assertEquals(4, errors.size(), () -> String.join("\n", errors));
    }

    @Test
    void capacityIsChecked() {
        List<String> errors = BookingFormValidator.validate(room, "Cours", "Prof", 21,
                date, "09:00", date, "10:00");
        assertTrue(errors.stream().anyMatch(error -> error.contains("capacite")));
    }

    @Test
    void endMustBeAfterStart() {
        List<String> errors = BookingFormValidator.validate(room, "Cours", "Prof", 10,
                date, "11:00", date, "11:00");
        assertTrue(errors.stream().anyMatch(error -> error.contains("strictement posterieure")));

        List<String> reversed = BookingFormValidator.validate(room, "Cours", "Prof", 10,
                date, "12:00", date, "10:00");
        assertTrue(reversed.stream().anyMatch(error -> error.contains("strictement posterieure")));
    }

    @Test
    void malformedTimeIsRejected() {
        List<String> errors = BookingFormValidator.validate(room, "Cours", "Prof", 10,
                date, "9h", date, "10:00");
        assertTrue(errors.stream().anyMatch(error -> error.contains("Heure invalide")));
    }
}
