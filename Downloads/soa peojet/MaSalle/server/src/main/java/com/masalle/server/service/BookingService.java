package com.masalle.server.service;

import com.masalle.dto.BookingRequest;
import com.masalle.dto.StatusUpdateRequest;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.NotificationCategory;
import com.masalle.model.Room;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.dao.BookingDao;
import com.masalle.server.dao.DataAccessException;
import com.masalle.server.dao.RoomDao;
import com.masalle.server.notification.BookingEventPublisher;
import com.masalle.server.notification.NoopBookingEventPublisher;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.ForbiddenException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.ValidationException;
import com.masalle.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Coeur metier des reservations.
 *
 * Toutes les ecritures utilisent BEGIN IMMEDIATE : SQLite prend immediatement le
 * verrou d'ecriture, ce qui serialise les demandes concurrentes. Les triggers de
 * la base constituent une seconde protection, independante de l'application.
 *
 * Deux parcours coexistent :
 *  - createBooking / cancelBooking : parcours historique REST legacy et SOAP,
 *    inchange, qui cree directement une reservation CONFIRMED ;
 *  - requestBooking / acceptRequest / refuseRequest : parcours "demande" avec
 *    validation par le proprietaire de la salle, sans casser le premier.
 */
public class BookingService {
    private static final Logger LOGGER = Logger.getLogger(BookingService.class.getName());

    private final DatabaseManager databaseManager;
    private final RoomDao roomDao;
    private final BookingDao bookingDao;
    private BookingEventPublisher eventPublisher;
    private NotificationService notificationService;

    public BookingService(DatabaseManager databaseManager, RoomDao roomDao, BookingDao bookingDao) {
        this(databaseManager, roomDao, bookingDao, NoopBookingEventPublisher.INSTANCE, null);
    }

    public BookingService(DatabaseManager databaseManager, RoomDao roomDao, BookingDao bookingDao,
                          BookingEventPublisher eventPublisher) {
        this(databaseManager, roomDao, bookingDao, eventPublisher, null);
    }

    public BookingService(DatabaseManager databaseManager, RoomDao roomDao, BookingDao bookingDao,
                          BookingEventPublisher eventPublisher, NotificationService notificationService) {
        this.databaseManager = databaseManager;
        this.roomDao = roomDao;
        this.bookingDao = bookingDao;
        this.eventPublisher = eventPublisher == null
                ? NoopBookingEventPublisher.INSTANCE : eventPublisher;
        this.notificationService = notificationService;
    }

    /** Permet au serveur REST d'attacher la persistance des notifications. */
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** Permet au serveur d'attacher un transport composite (RMI + JMS) apres construction. */
    public void setEventPublisher(BookingEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher == null
                ? NoopBookingEventPublisher.INSTANCE : eventPublisher;
    }

    public List<Booking> getAllBookings() {
        return bookingDao.findAll();
    }

    public Booking getBooking(long id) {
        if (id <= 0) {
            throw new ValidationException("L'identifiant de la reservation doit etre positif");
        }
        return bookingDao.findById(id)
                .orElseThrow(() -> new NotFoundException("Reservation introuvable : id=" + id));
    }

    public List<Booking> getBookingsForRoom(long roomId) {
        if (roomId <= 0) {
            throw new ValidationException("L'identifiant de la salle doit etre positif");
        }
        return bookingDao.findByRoomId(roomId);
    }

    public List<Booking> getBookingsForUser(long userId) {
        return bookingDao.findByUserId(userId);
    }

    public Booking getBookingForUser(long userId, long id) {
        Booking booking = getBooking(id);
        if (booking.getUserId() == null || booking.getUserId() != userId) {
            // On masque l'existence d'une reservation d'un autre utilisateur.
            throw new NotFoundException("Reservation introuvable : id=" + id);
        }
        return booking;
    }

    public List<Booking> getRequestsForOwner(long ownerId) {
        return bookingDao.findPendingByOwnerId(ownerId);
    }

    public List<Booking> getBookingsForOwner(long ownerId) {
        return bookingDao.findByOwnerId(ownerId);
    }

    /**
     * Verifie la disponibilite sans reserver. Utilise par SOAP et par l'interface.
     */
    public Availability checkAvailability(long roomId, String startDateTime, String endDateTime) {
        if (roomId <= 0) {
            throw new ValidationException("L'identifiant de la salle doit etre positif");
        }
        Room room = roomDao.findById(roomId)
                .orElseThrow(() -> new NotFoundException("Salle introuvable : id=" + roomId));
        TimeRange range = parseRange(startDateTime, endDateTime);

        if (!room.canBeBooked()) {
            return new Availability(roomId, room.getName(), room.getCapacity(), false,
                    "La salle " + room.getName() + " est administrativement hors service.");
        }

        try (Connection connection = databaseManager.openConnection()) {
            List<Booking> overlaps = bookingDao.findOverlapping(connection, roomId,
                    range.start(), range.end(), null);
            if (!overlaps.isEmpty()) {
                Booking conflict = overlaps.get(0);
                return new Availability(roomId, room.getName(), room.getCapacity(), false,
                        "Creneau indisponible : la salle est deja reservee de "
                                + DateTimeUtil.display(conflict.getStartDateTime()) + " a "
                                + DateTimeUtil.display(conflict.getEndDateTime())
                                + " (" + conflict.getTitle() + ").");
            }
            return new Availability(roomId, room.getName(), room.getCapacity(), true,
                    "La salle " + room.getName() + " est disponible sur ce creneau.");
        } catch (SQLException ex) {
            throw new DataAccessException("Verification de disponibilite impossible", ex);
        }
    }

    /**
     * Cree une reservation confirmee (parcours historique REST / SOAP).
     */
    public Booking createBooking(BookingRequest request) {
        validateRequest(request);
        TimeRange range = parseRange(request.getStartDateTime(), request.getEndDateTime());
        String title = required(request.getTitle(), "Le titre", 2, 120);
        String organizer = required(request.getOrganizer(), "L'organisateur", 2, 100);

        try (Connection connection = databaseManager.openConnection();
             Statement transaction = connection.createStatement()) {
            transaction.execute("BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                Room room = roomDao.findById(connection, request.getRoomId())
                        .orElseThrow(() -> new NotFoundException(
                                "Salle introuvable : id=" + request.getRoomId()));

                if (!room.canBeBooked()) {
                    throw new ConflictException("La salle " + room.getName() + " est hors service.");
                }
                if (request.getParticipants() > room.getCapacity()) {
                    throw new ValidationException("Capacite depassee : " + request.getParticipants()
                            + " participants pour une salle de " + room.getCapacity() + " places.");
                }

                List<Booking> overlaps = bookingDao.findOverlapping(connection, room.getId(),
                        range.start(), range.end(), null);
                if (!overlaps.isEmpty()) {
                    Booking conflict = overlaps.get(0);
                    throw new ConflictException("Chevauchement detecte avec la reservation #"
                            + conflict.getId() + " (" + conflict.getTitle() + ") de "
                            + DateTimeUtil.display(conflict.getStartDateTime()) + " a "
                            + DateTimeUtil.display(conflict.getEndDateTime()) + ".");
                }

                Booking booking = new Booking();
                booking.setRoomId(room.getId());
                booking.setRoomName(room.getName());
                booking.setTitle(title);
                booking.setOrganizer(organizer);
                booking.setParticipants(request.getParticipants());
                booking.setStartDateTime(range.start());
                booking.setEndDateTime(range.end());
                booking.setStatus(BookingStatus.CONFIRMED);
                booking.setCreatedAt(DateTimeUtil.now());

                long id = bookingDao.insert(connection, booking);
                booking.setId(id);
                transaction.execute("COMMIT");
                committed = true;
                notifySafely(() -> eventPublisher.bookingCreated(booking));
                notifyRoomOwner(room, "Reservation confirmee",
                        "La salle " + room.getName() + " vient d'etre reservee par "
                                + organizer + " (" + title + ").",
                        NotificationCategory.BOOKING_REQUEST, booking);
                return booking;
            } catch (SQLException ex) {
                throw translateSql(ex);
            } finally {
                if (!committed) {
                    rollback(transaction);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Transaction de reservation impossible", ex);
        }
    }

    /**
     * Cree une demande de reservation PENDING pour un utilisateur authentifie.
     * La demande ne bloque pas le creneau tant qu'elle n'est pas acceptee.
     */
    public Booking requestBooking(long userId, BookingRequest request) {
        validateRequest(request);
        if (userId <= 0) {
            throw new ValidationException("L'identifiant de l'utilisateur doit etre positif");
        }
        TimeRange range = parseRange(request.getStartDateTime(), request.getEndDateTime());
        String title = required(request.getTitle(), "Le titre", 2, 120);
        String organizer = required(request.getOrganizer(), "L'organisateur", 2, 100);

        try (Connection connection = databaseManager.openConnection();
             Statement transaction = connection.createStatement()) {
            transaction.execute("BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                Room room = roomDao.findById(connection, request.getRoomId())
                        .orElseThrow(() -> new NotFoundException(
                                "Salle introuvable : id=" + request.getRoomId()));
                if (!room.canBeBooked()) {
                    throw new ConflictException("La salle " + room.getName() + " est hors service.");
                }
                if (request.getParticipants() > room.getCapacity()) {
                    throw new ValidationException("Capacite depassee : " + request.getParticipants()
                            + " participants pour une salle de " + room.getCapacity() + " places.");
                }
                List<Booking> overlaps = bookingDao.findOverlapping(connection, room.getId(),
                        range.start(), range.end(), null);
                if (!overlaps.isEmpty()) {
                    Booking conflict = overlaps.get(0);
                    throw new ConflictException("Ce creneau est deja reserve (#"
                            + conflict.getId() + " : " + conflict.getTitle() + ").");
                }

                Booking booking = new Booking();
                booking.setRoomId(room.getId());
                booking.setRoomName(room.getName());
                booking.setUserId(userId);
                booking.setTitle(title);
                booking.setOrganizer(organizer);
                booking.setParticipants(request.getParticipants());
                booking.setStartDateTime(range.start());
                booking.setEndDateTime(range.end());
                booking.setStatus(BookingStatus.PENDING);
                booking.setCreatedAt(DateTimeUtil.now());
                long id = bookingDao.insert(connection, booking);
                booking.setId(id);
                transaction.execute("COMMIT");
                committed = true;
                notifySafely(() -> eventPublisher.bookingCreated(booking));
                notifyRoomOwner(room, "Nouvelle demande de reservation",
                        organizer + " demande la salle " + room.getName() + " le "
                                + DateTimeUtil.display(range.start()) + " (" + title + ").",
                        NotificationCategory.BOOKING_REQUEST, booking);
                return booking;
            } catch (SQLException ex) {
                throw translateSql(ex);
            } finally {
                if (!committed) {
                    rollback(transaction);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Transaction de demande impossible", ex);
        }
    }

    /**
     * Annule logiquement une reservation (statut CANCELLED + cancelled_at).
     * La ligne reste visible dans l'historique.
     */
    public Booking cancelBooking(long id) {
        if (id <= 0) {
            throw new ValidationException("L'identifiant de la reservation doit etre positif");
        }
        try (Connection connection = databaseManager.openConnection();
             Statement transaction = connection.createStatement()) {
            transaction.execute("BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                Booking booking = bookingDao.findById(connection, id)
                        .orElseThrow(() -> new NotFoundException("Reservation introuvable : id=" + id));
                if (booking.getStatus() == BookingStatus.CANCELLED) {
                    throw new ConflictException("La reservation #" + id + " est deja annulee.");
                }
                String cancelledAt = DateTimeUtil.now();
                bookingDao.markCancelled(connection, id, cancelledAt);
                booking.setStatus(BookingStatus.CANCELLED);
                booking.setCancelledAt(cancelledAt);
                transaction.execute("COMMIT");
                committed = true;
                notifySafely(() -> eventPublisher.bookingCancelled(booking));
                return booking;
            } catch (SQLException ex) {
                throw translateSql(ex);
            } finally {
                if (!committed) {
                    rollback(transaction);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Transaction d'annulation impossible", ex);
        }
    }

    /** Annulation par l'utilisateur demandeur, avec controle de propriete. */
    public Booking cancelBookingAsUser(long userId, long id) {
        Booking booking = getBookingForUser(userId, id);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException("La reservation #" + id + " est deja annulee.");
        }
        if (booking.getStatus() == BookingStatus.REFUSED) {
            throw new ConflictException("La demande #" + id + " a deja ete refusee.");
        }
        Booking cancelled = cancelBookingInternal(id);
        notifyRoomOwnerById(cancelled.getRoomId(), "Reservation annulee",
                cancelled.getOrganizer() + " a annule la reservation #" + id
                        + " (" + cancelled.getTitle() + ").",
                cancelled);
        return cancelled;
    }

    public Booking acceptRequest(long ownerId, long bookingId, String comment) {
        return decide(ownerId, bookingId, BookingStatus.ACCEPTED, comment);
    }

    public Booking refuseRequest(long ownerId, long bookingId, String comment) {
        return decide(ownerId, bookingId, BookingStatus.REFUSED, comment);
    }

    private Booking decide(long ownerId, long bookingId, BookingStatus decision, String comment) {
        if (ownerId <= 0) {
            throw new ValidationException("L'identifiant du proprietaire doit etre positif");
        }
        try (Connection connection = databaseManager.openConnection();
             Statement transaction = connection.createStatement()) {
            transaction.execute("BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                Booking booking = bookingDao.findById(connection, bookingId)
                        .orElseThrow(() -> new NotFoundException(
                                "Reservation introuvable : id=" + bookingId));
                Room room = roomDao.findById(connection, booking.getRoomId())
                        .orElseThrow(() -> new NotFoundException(
                                "Salle introuvable : id=" + booking.getRoomId()));
                if (room.getOwnerId() == null || room.getOwnerId() != ownerId) {
                    throw new NotFoundException("Demande introuvable : id=" + bookingId);
                }
                if (booking.getStatus() != BookingStatus.PENDING) {
                    throw new ConflictException("La demande #" + bookingId
                            + " a deja ete traitee (statut actuel : "
                            + booking.getStatus().getLabel() + ").");
                }
                if (decision == BookingStatus.ACCEPTED) {
                    if (!room.canBeBooked()) {
                        throw new ConflictException("La salle " + room.getName() + " est hors service.");
                    }
                    List<Booking> overlaps = bookingDao.findOverlapping(connection, room.getId(),
                            booking.getStartDateTime(), booking.getEndDateTime(), bookingId);
                    if (!overlaps.isEmpty()) {
                        Booking conflict = overlaps.get(0);
                        throw new ConflictException("Impossible d'accepter : chevauchement avec la reservation #"
                                + conflict.getId() + " (" + conflict.getTitle() + ").");
                    }
                }
                String decidedAt = DateTimeUtil.now();
                String safeComment = comment == null ? null : comment.trim();
                bookingDao.markDecision(connection, bookingId, decision, decidedAt, safeComment);
                booking.setStatus(decision);
                booking.setDecidedAt(decidedAt);
                booking.setDecisionComment(safeComment);
                transaction.execute("COMMIT");
                committed = true;
                if (decision == BookingStatus.ACCEPTED) {
                    notifySafely(() -> eventPublisher.bookingAccepted(booking));
                    if (booking.getUserId() != null) {
                        notificationServiceSafe().notifyUser(booking.getUserId(),
                                "Demande acceptee",
                                "Votre demande #" + bookingId + " pour " + room.getName()
                                        + " a ete acceptee."
                                        + (safeComment == null || safeComment.isBlank()
                                        ? "" : " Commentaire : " + safeComment),
                                NotificationCategory.BOOKING_ACCEPTED, bookingId, room.getId());
                    }
                } else if (booking.getUserId() != null) {
                    notifySafely(() -> eventPublisher.bookingRefused(booking));
                    notificationServiceSafe().notifyUser(booking.getUserId(),
                            "Demande refusee",
                            "Votre demande #" + bookingId + " pour " + room.getName()
                                    + " a ete refusee."
                                    + (safeComment == null || safeComment.isBlank()
                                    ? "" : " Motif : " + safeComment),
                            NotificationCategory.BOOKING_REFUSED, bookingId, room.getId());
                }
                return booking;
            } catch (SQLException ex) {
                throw translateSql(ex);
            } finally {
                if (!committed) {
                    rollback(transaction);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Transaction de decision impossible", ex);
        }
    }

    /** Intervention ADMIN encadree par les memes regles metier. */
    public Booking adminSetStatus(long adminId, long bookingId, StatusUpdateRequest request) {
        if (request == null || request.getStatus() == null) {
            throw new ValidationException("Le statut cible est obligatoire");
        }
        BookingStatus target = request.getStatus();
        Booking booking = getBooking(bookingId);
        if (booking.getStatus() == target) {
            throw new ConflictException("La reservation #" + bookingId
                    + " possede deja le statut " + target.getLabel() + ".");
        }
        if (target.isActive()) {
            Room room = roomDao.findById(booking.getRoomId())
                    .orElseThrow(() -> new NotFoundException(
                            "Salle introuvable : id=" + booking.getRoomId()));
            if (!room.canBeBooked()) {
                throw new ConflictException("La salle " + room.getName() + " est hors service.");
            }
        }
        try (Connection connection = databaseManager.openConnection();
             Statement transaction = connection.createStatement()) {
            transaction.execute("BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                if (target.isActive()) {
                    List<Booking> overlaps = bookingDao.findOverlapping(connection, booking.getRoomId(),
                            booking.getStartDateTime(), booking.getEndDateTime(), bookingId);
                    if (!overlaps.isEmpty()) {
                        Booking conflict = overlaps.get(0);
                        throw new ConflictException("Chevauchement avec la reservation #"
                                + conflict.getId() + " (" + conflict.getTitle() + ").");
                    }
                }
                if (target == BookingStatus.CANCELLED) {
                    String cancelledAt = DateTimeUtil.now();
                    bookingDao.markCancelled(connection, bookingId, cancelledAt);
                    booking.setStatus(BookingStatus.CANCELLED);
                    booking.setCancelledAt(cancelledAt);
                } else {
                    String decidedAt = DateTimeUtil.now();
                    String comment = request.getComment() == null ? null : request.getComment().trim();
                    bookingDao.markDecision(connection, bookingId, target, decidedAt, comment);
                    booking.setStatus(target);
                    booking.setDecidedAt(decidedAt);
                    booking.setDecisionComment(comment);
                }
                transaction.execute("COMMIT");
                committed = true;
                if (booking.getUserId() != null) {
                    String title = target == BookingStatus.CANCELLED ? "Reservation annulee"
                            : "Statut de reservation modifie";
                    notificationServiceSafe().notifyUser(booking.getUserId(), title,
                            "La reservation #" + bookingId + " (" + booking.getTitle()
                                    + ") est desormais : " + target.getLabel() + ".",
                            target == BookingStatus.CANCELLED
                                    ? NotificationCategory.BOOKING_CANCELLED
                                    : NotificationCategory.SYSTEM,
                            bookingId, booking.getRoomId());
                }
                return booking;
            } catch (SQLException ex) {
                throw translateSql(ex);
            } finally {
                if (!committed) {
                    rollback(transaction);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Transaction de changement de statut impossible", ex);
        }
    }

    private Booking cancelBookingInternal(long id) {
        try (Connection connection = databaseManager.openConnection();
             Statement transaction = connection.createStatement()) {
            transaction.execute("BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                Booking booking = bookingDao.findById(connection, id)
                        .orElseThrow(() -> new NotFoundException("Reservation introuvable : id=" + id));
                if (booking.getStatus() == BookingStatus.CANCELLED) {
                    throw new ConflictException("La reservation #" + id + " est deja annulee.");
                }
                String cancelledAt = DateTimeUtil.now();
                bookingDao.markCancelled(connection, id, cancelledAt);
                booking.setStatus(BookingStatus.CANCELLED);
                booking.setCancelledAt(cancelledAt);
                transaction.execute("COMMIT");
                committed = true;
                notifySafely(() -> eventPublisher.bookingCancelled(booking));
                return booking;
            } catch (SQLException ex) {
                throw translateSql(ex);
            } finally {
                if (!committed) {
                    rollback(transaction);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Transaction d'annulation impossible", ex);
        }
    }

    private void validateRequest(BookingRequest request) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        if (request.getRoomId() == null || request.getRoomId() <= 0) {
            throw new ValidationException("La salle est obligatoire");
        }
        if (request.getParticipants() == null || request.getParticipants() <= 0) {
            throw new ValidationException("Le nombre de participants doit etre positif");
        }
    }

    private TimeRange parseRange(String startValue, String endValue) {
        try {
            LocalDateTime start = DateTimeUtil.parse(startValue);
            LocalDateTime end = DateTimeUtil.parse(endValue);
            if (!end.isAfter(start)) {
                throw new ValidationException("La date de fin doit etre strictement posterieure a la date de debut");
            }
            return new TimeRange(DateTimeUtil.normalize(startValue), DateTimeUtil.normalize(endValue));
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Format de date invalide. Utilisez le format ISO : 2026-12-10T09:00");
        }
    }

    private String required(String value, String label, int min, int max) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(label + " est obligatoire");
        }
        String trimmed = value.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new ValidationException(label + " doit contenir entre " + min + " et " + max + " caracteres");
        }
        return trimmed;
    }

    private void notifyRoomOwner(Room room, String title, String message,
                                 NotificationCategory category, Booking booking) {
        if (room.getOwnerId() != null) {
            notificationServiceSafe().notifyUser(room.getOwnerId(), title, message,
                    category, booking.getId(), room.getId());
        }
    }

    private void notifyRoomOwnerById(long roomId, String title, String message, Booking booking) {
        NotificationService service = notificationServiceSafe();
        roomDao.findById(roomId).ifPresent(room -> {
            if (room.getOwnerId() != null) {
                service.notifyUser(room.getOwnerId(), title, message,
                        NotificationCategory.BOOKING_CANCELLED, booking.getId(), roomId);
            }
        });
    }

    private NotificationService notificationServiceSafe() {
        if (notificationService == null) {
            return new NotificationService(
                    new com.masalle.server.dao.NotificationDao(databaseManager),
                    new com.masalle.server.dao.UserDao(databaseManager)) {
            };
        }
        return notificationService;
    }

    private void rollback(Statement transaction) {
        try {
            transaction.execute("ROLLBACK");
        } catch (SQLException ignored) {
            // La transaction peut deja etre fermee apres un RAISE(ABORT).
        }
    }

    /**
     * Une notification ne doit jamais faire echouer une operation metier deja
     * validee en base. On journalise donc l'erreur et on continue.
     */
    private void notifySafely(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Notification de reservation impossible", ex);
        }
    }

    private RuntimeException translateSql(SQLException ex) {
        String message = ex.getMessage() == null ? "" : ex.getMessage();
        if (message.contains("BOOKING_OVERLAP")) {
            return new ConflictException("Chevauchement detecte : cette salle est deja reservee sur ce creneau.");
        }
        if (message.contains("CAPACITY_EXCEEDED")) {
            return new ValidationException("Capacite depassee : le nombre de participants est superieur a la capacite de la salle.");
        }
        if (message.contains("ROOM_NOT_AVAILABLE")) {
            return new ConflictException("La salle est hors service et ne peut pas etre reservee.");
        }
        if (message.contains("UNIQUE")) {
            return new ConflictException("Conflit d'integrite : cette valeur existe deja.");
        }
        if (message.contains("FOREIGN KEY")) {
            return new ConflictException("Conflit d'integrite : la salle referencee n'existe plus.");
        }
        return new DataAccessException("Erreur SQLite pendant la reservation : " + message, ex);
    }

    private record TimeRange(String start, String end) {
    }
}
