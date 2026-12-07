package com.masalle.client.ui;

import com.masalle.model.Room;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Validation pure (sans JavaFX) du formulaire de reservation.
 * Elle est testable unitairement et reproduit volontairement les controles
 * essentiels du serveur ; le serveur reste neanmoins l'autorite finale.
 */
public final class BookingFormValidator {
    private BookingFormValidator() {
    }

    public static List<String> validate(Room room, String title, String organizer, Integer participants,
                                        LocalDate startDate, String startTime,
                                        LocalDate endDate, String endTime) {
        List<String> errors = new ArrayList<>();
        if (room == null) {
            errors.add("Selectionnez une salle.");
        }
        if (title == null || title.trim().length() < 2 || title.trim().length() > 120) {
            errors.add("Le titre doit contenir entre 2 et 120 caracteres.");
        }
        if (organizer == null || organizer.trim().length() < 2 || organizer.trim().length() > 100) {
            errors.add("L'organisateur doit contenir entre 2 et 100 caracteres.");
        }
        if (participants == null || participants <= 0) {
            errors.add("Le nombre de participants doit etre positif.");
        } else if (room != null && participants > room.getCapacity()) {
            errors.add("La capacite de la salle est de " + room.getCapacity() + " places.");
        }
        if (startDate == null || endDate == null) {
            errors.add("Les dates de debut et de fin sont obligatoires.");
        }
        if (startTime == null || endTime == null || startTime.isBlank() || endTime.isBlank()) {
            errors.add("Les heures de debut et de fin sont obligatoires.");
        }
        if (errors.isEmpty()) {
            try {
                LocalDateTime start = combine(startDate, startTime);
                LocalDateTime end = combine(endDate, endTime);
                if (!end.isAfter(start)) {
                    errors.add("La fin doit etre strictement posterieure au debut.");
                }
            } catch (DateTimeParseException ex) {
                errors.add("Heure invalide. Utilisez le format HH:mm.");
            }
        }
        return errors;
    }

    public static LocalDateTime combine(LocalDate date, String time) {
        return LocalDateTime.of(date, LocalTime.parse(time, DateTimeFormatter.ofPattern("HH:mm")));
    }

    public static String toIso(LocalDate date, String time) {
        return combine(date, time).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }
}
