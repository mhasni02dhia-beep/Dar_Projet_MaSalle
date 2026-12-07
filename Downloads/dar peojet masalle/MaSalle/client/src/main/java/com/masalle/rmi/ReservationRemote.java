package com.masalle.rmi;

import com.masalle.dto.AvailabilityView;
import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.model.Room;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Contrat RMI distant pour les operations de reservation MaSalle.
 *
 * Complete le hub RMI de notifications ({@link com.masalle.notification.NotificationHub})
 * sans le remplacer. L'implementation serveur reutilise strictement les memes
 * services metier (BookingService / RoomService) et les memes regles
 * d'autorisation que REST et SOAP : aucune regle n'est dupliquee ici.
 *
 * Authentification : les operations protegees attendent le token Bearer
 * renvoye par POST /api/auth/login (ou RMI {@code bookRoom}), transmis en
 * premier argument. Le serveur verifie l'identite et le role a chaque appel.
 *
 * Tous les objets echanges sont {@link java.io.Serializable}. Toute methode
 * peut lever {@link RemoteException} (reseau, serveur arrete, erreur distante)
 * ou une {@code RemoteException} encapsulant une erreur metier.
 */
public interface ReservationRemote extends Remote {

    /** Nom d'enregistrement dans le registre RMI. */
    String SERVICE_NAME = "MaSalleReservationService";

    /** Sonde de sante RMI. */
    String ping() throws RemoteException;

    /**
     * Verifie la disponibilite d'une salle sur un creneau sans reserver.
     * Endpoint public (comme la version SOAP historique).
     */
    AvailabilityView checkRoomAvailability(long roomId, String startDateTime, String endDateTime)
            throws RemoteException;

    /** Salles reservables (statut AVAILABLE). */
    List<Room> getAvailableRooms() throws RemoteException;

    /** Salles reservables qui restent libres sur le creneau demande. */
    List<Room> getAvailableRooms(String startDateTime, String endDateTime) throws RemoteException;

    /**
     * Cree une demande de reservation pour l'utilisateur authentifie.
     * Parcours "demande" : statut PENDING, memes regles que POST /api/my/bookings.
     *
     * @param token token Bearer de session
     */
    Booking bookRoom(String token, BookingRequest request) throws RemoteException;

    /**
     * OWNER : accepter une demande PENDING sur une salle qui lui appartient.
     */
    Booking acceptBooking(String token, long bookingId, String comment) throws RemoteException;

    /**
     * OWNER : refuser une demande PENDING sur une salle qui lui appartient.
     */
    Booking refuseBooking(String token, long bookingId, String comment) throws RemoteException;

    /**
     * Annuler une reservation. Un USER annule la sienne ; un OWNER annule une
     * reservation portant sur une salle qui lui appartient ; un ADMIN annule
     * toute reservation. La ligne est conservee (statut CANCELLED).
     */
    Booking cancelBooking(String token, long bookingId) throws RemoteException;

    /** Lit une reservation ; l'appelant doit en etre proprietaire ou ADMIN. */
    Booking getBooking(String token, long bookingId) throws RemoteException;

    /** Reservations/demandes de l'utilisateur authentifie. */
    List<Booking> getMyBookings(String token) throws RemoteException;
}
