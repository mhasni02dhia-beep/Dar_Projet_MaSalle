package com.masalle.server.rmi;

import com.masalle.dto.AvailabilityView;
import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.model.Role;
import com.masalle.model.Room;
import com.masalle.rmi.ReservationRemote;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.RoomService;

import java.io.Serial;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Implementation distante RMI des operations de reservation.
 *
 * Ne contient AUCUNE regle metier : delegue integralement aux services
 * existants (BookingService / RoomService / AuthService). Les regles de
 * capacite, de chevauchement, les transactions SQLite et les autorisations
 * restent identiques a REST/SOAP. Les erreurs metier sont encapsulees dans
 * une {@link RemoteException} propagee au client.
 */
public class ReservationRemoteImpl extends UnicastRemoteObject implements ReservationRemote {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final Logger LOGGER = Logger.getLogger(ReservationRemoteImpl.class.getName());

    private final BookingService bookingService;
    private final RoomService roomService;
    private final AuthService authService;

    public ReservationRemoteImpl(BookingService bookingService, RoomService roomService,
                                 AuthService authService) throws RemoteException {
        this(bookingService, roomService, authService, 0);
    }

    /** @param exportPort port FIXE d'export (0 = dynamique ; multi-VM : ex. 1100). */
    public ReservationRemoteImpl(BookingService bookingService, RoomService roomService,
                                 AuthService authService, int exportPort) throws RemoteException {
        super(exportPort);
        this.bookingService = bookingService;
        this.roomService = roomService;
        this.authService = authService;
    }

    @Override
    public String ping() {
        return "MaSalle RMI reservation OK";
    }

    @Override
    public AvailabilityView checkRoomAvailability(long roomId, String startDateTime, String endDateTime)
            throws RemoteException {
        try {
            com.masalle.server.service.Availability a =
                    bookingService.checkAvailability(roomId, startDateTime, endDateTime);
            return new AvailabilityView(a.roomId(), a.roomName(), a.capacity(), a.available(), a.message());
        } catch (RuntimeException ex) {
            throw remote("checkRoomAvailability", ex);
        }
    }

    @Override
    public List<Room> getAvailableRooms() throws RemoteException {
        try {
            return roomService.getAllRooms().stream().filter(Room::canBeBooked).toList();
        } catch (RuntimeException ex) {
            throw remote("getAvailableRooms", ex);
        }
    }

    @Override
    public List<Room> getAvailableRooms(String startDateTime, String endDateTime) throws RemoteException {
        try {
            List<Room> result = new ArrayList<>();
            for (Room room : roomService.getAllRooms()) {
                if (!room.canBeBooked()) {
                    continue;
                }
                if (room.getId() == null) {
                    continue;
                }
                com.masalle.server.service.Availability a =
                        bookingService.checkAvailability(room.getId(), startDateTime, endDateTime);
                if (a.available()) {
                    result.add(room);
                }
            }
            return result;
        } catch (RuntimeException ex) {
            throw remote("getAvailableRooms", ex);
        }
    }

    @Override
    public Booking bookRoom(String token, BookingRequest request) throws RemoteException {
        try {
            AuthPrincipal principal = requireRole(token, Role.USER, Role.OWNER, Role.ADMIN);
            if (request == null) {
                throw new IllegalArgumentException("La requete de reservation est obligatoire");
            }
            // Meme parcours metier que REST USER : creation d'une demande PENDING.
            return bookingService.requestBooking(principal.userId(), request);
        } catch (RuntimeException ex) {
            throw remote("bookRoom", ex);
        }
    }

    @Override
    public Booking acceptBooking(String token, long bookingId, String comment) throws RemoteException {
        try {
            AuthPrincipal principal = requireRole(token, Role.OWNER);
            return bookingService.acceptRequest(principal.userId(), bookingId, comment);
        } catch (RuntimeException ex) {
            throw remote("acceptBooking", ex);
        }
    }

    @Override
    public Booking refuseBooking(String token, long bookingId, String comment) throws RemoteException {
        try {
            AuthPrincipal principal = requireRole(token, Role.OWNER);
            return bookingService.refuseRequest(principal.userId(), bookingId, comment);
        } catch (RuntimeException ex) {
            throw remote("refuseBooking", ex);
        }
    }

    @Override
    public Booking cancelBooking(String token, long bookingId) throws RemoteException {
        try {
            AuthPrincipal principal = authenticate(token);
            return switch (principal.role()) {
                case USER -> bookingService.cancelBookingAsUser(principal.userId(), bookingId);
                case ADMIN -> bookingService.cancelBooking(bookingId);
                case OWNER -> cancelBookingAsOwner(principal.userId(), bookingId);
            };
        } catch (RuntimeException ex) {
            throw remote("cancelBooking", ex);
        }
    }

    @Override
    public Booking getBooking(String token, long bookingId) throws RemoteException {
        try {
            AuthPrincipal principal = authenticate(token);
            Booking booking = bookingService.getBooking(bookingId);
            if (principal.role() == Role.ADMIN) {
                return booking;
            }
            boolean own = booking.getUserId() != null && booking.getUserId() == principal.userId();
            if (own) {
                return booking;
            }
            if (principal.role() == Role.OWNER && roomService != null) {
                Room room = roomService.getRoom(booking.getRoomId());
                if (room.getOwnerId() != null && room.getOwnerId() == principal.userId()) {
                    return booking;
                }
            }
            throw new IllegalStateException("Reservation introuvable : id=" + bookingId);
        } catch (RuntimeException ex) {
            throw remote("getBooking", ex);
        }
    }

    @Override
    public List<Booking> getMyBookings(String token) throws RemoteException {
        try {
            AuthPrincipal principal = authenticate(token);
            return bookingService.getBookingsForUser(principal.userId());
        } catch (RuntimeException ex) {
            throw remote("getMyBookings", ex);
        }
    }

    private Booking cancelBookingAsOwner(long ownerId, long bookingId) {
        Booking booking = bookingService.getBooking(bookingId);
        Room room = roomService.getRoom(booking.getRoomId());
        if (room.getOwnerId() == null || room.getOwnerId() != ownerId) {
            throw new IllegalStateException("Salle introuvable pour cette reservation");
        }
        return bookingService.cancelBooking(bookingId);
    }

    private AuthPrincipal authenticate(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Authentification requise : token Bearer manquant");
        }
        try {
            return authService.authenticate(token);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Authentification refusee : " + ex.getMessage(), ex);
        }
    }

    private AuthPrincipal requireRole(String token, Role... allowed) {
        AuthPrincipal principal = authenticate(token);
        for (Role role : allowed) {
            if (principal.role() == role) {
                return principal;
            }
        }
        throw new IllegalStateException("Acces refuse : role insuffisant (role=" + principal.role() + ")");
    }

    private RemoteException remote(String operation, RuntimeException ex) {
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        LOGGER.fine("RMI " + operation + " refuse : " + message);
        return new RemoteException(operation + " : " + message, ex);
    }
}
