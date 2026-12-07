package com.masalle.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Utilitaires de dates partages.
 * Le stockage SQLite utilise toujours le format ISO local a la seconde
 * (yyyy-MM-dd'T'HH:mm:ss) : la comparaison textuelle de deux dates ISO est
 * alors equivalente a leur comparaison chronologique, ce qui simplifie les
 * requetes SQL de chevauchement.
 */
public final class DateTimeUtil {
    public static final DateTimeFormatter STORAGE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    public static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    public static final DateTimeFormatter DATE_DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DateTimeUtil() {
    }

    /**
     * Accepte 2026-12-10T09:00 comme 2026-12-10T09:00:00.
     *
     * @throws DateTimeParseException si la valeur n'est pas une date ISO locale
     */
    public static LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            throw new DateTimeParseException("La date est obligatoire", String.valueOf(value), 0);
        }
        return LocalDateTime.parse(value.trim(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    public static String normalize(String value) {
        return parse(value).withNano(0).format(STORAGE_FORMAT);
    }

    public static String now() {
        return LocalDateTime.now().withNano(0).format(STORAGE_FORMAT);
    }

    public static String display(String isoValue) {
        if (isoValue == null || isoValue.isBlank()) {
            return "";
        }
        try {
            return LocalDateTime.parse(isoValue, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .format(DISPLAY_FORMAT);
        } catch (DateTimeParseException ex) {
            return isoValue;
        }
    }

    public static String displayDate(String isoValue) {
        if (isoValue == null || isoValue.isBlank()) {
            return "";
        }
        try {
            return LocalDateTime.parse(isoValue, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .format(DATE_DISPLAY_FORMAT);
        } catch (DateTimeParseException ex) {
            return isoValue;
        }
    }

    public static boolean isSameDay(String isoValue, LocalDate date) {
        try {
            return parse(isoValue).toLocalDate().equals(date);
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    /** Arrondit a la demi-heure superieure, utile pour proposer un creneau par defaut. */
    public static LocalDateTime nextHalfHour(LocalDateTime reference) {
        int minute = reference.getMinute();
        int add = minute == 0 ? 0 : (minute <= 30 ? 30 - minute : 60 - minute);
        return reference.plusMinutes(add).withSecond(0).withNano(0);
    }
}
