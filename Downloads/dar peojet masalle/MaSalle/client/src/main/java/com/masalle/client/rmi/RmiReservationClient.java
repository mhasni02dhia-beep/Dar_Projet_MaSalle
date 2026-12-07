package com.masalle.client.rmi;

import com.masalle.config.AppConfig;
import com.masalle.dto.AvailabilityView;
import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.model.Room;
import com.masalle.rmi.ReservationRemote;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.List;

/**
 * Client RMI des operations de reservation.
 *
 * Recupere {@link ReservationRemote} via {@code Registry.lookup(name)} et
 * effectue de vrais appels distants. Toutes les erreurs reseau/metier sont
 * remontees en {@link RmiRemoteException} ; une panne du serveur ou du registre
 * ne fait jamais planter l'appelant silencieusement. Reessayer via
 * {@link #reconnect()}.
 */
public final class RmiReservationClient implements AutoCloseable {

    private final String host;
    private final int port;
    private final String serviceName;

    private volatile ReservationRemote remote;

    public RmiReservationClient() {
        this(AppConfig.rmiHost(), AppConfig.rmiPort(), ReservationRemote.SERVICE_NAME);
    }

    public RmiReservationClient(String host, int port) {
        this(host, port, ReservationRemote.SERVICE_NAME);
    }

    public RmiReservationClient(String host, int port, String serviceName) {
        this.host = host == null || host.isBlank() ? "localhost" : host.trim();
        this.port = port;
        this.serviceName = serviceName == null || serviceName.isBlank()
                ? ReservationRemote.SERVICE_NAME : serviceName.trim();
    }

    /** Connecte au registre et resout le service distant. */
    public synchronized ReservationRemote connect()
            throws RemoteException, NotBoundException {
        Registry registry = LocateRegistry.getRegistry(host, port);
        this.remote = (ReservationRemote) registry.lookup(serviceName);
        return remote;
    }

    public synchronized boolean reconnect() {
        try {
            connect();
            return true;
        } catch (RemoteException | NotBoundException ex) {
            this.remote = null;
            return false;
        }
    }

    public boolean isConnected() {
        return remote != null;
    }

    public String getServiceName() {
        return serviceName;
    }

    private ReservationRemote remote() {
        ReservationRemote current = remote;
        if (current == null) {
            throw new RmiRemoteException("Client RMI non connecte : appelez connect()");
        }
        return current;
    }

    public String ping() throws RmiRemoteException {
        try {
            return remote().ping();
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur ping()", ex);
        }
    }

    public AvailabilityView checkRoomAvailability(long roomId, String startDateTime, String endDateTime)
            throws RmiRemoteException {
        try {
            return remote().checkRoomAvailability(roomId, startDateTime, endDateTime);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur checkRoomAvailability", ex);
        }
    }

    public List<Room> getAvailableRooms() throws RmiRemoteException {
        try {
            return remote().getAvailableRooms();
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur getAvailableRooms", ex);
        }
    }

    public List<Room> getAvailableRooms(String startDateTime, String endDateTime) throws RmiRemoteException {
        try {
            return remote().getAvailableRooms(startDateTime, endDateTime);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur getAvailableRooms", ex);
        }
    }

    public Booking bookRoom(String token, BookingRequest request) throws RmiRemoteException {
        try {
            return remote().bookRoom(token, request);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur bookRoom", ex);
        }
    }

    public Booking acceptBooking(String token, long bookingId, String comment) throws RmiRemoteException {
        try {
            return remote().acceptBooking(token, bookingId, comment);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur acceptBooking", ex);
        }
    }

    public Booking refuseBooking(String token, long bookingId, String comment) throws RmiRemoteException {
        try {
            return remote().refuseBooking(token, bookingId, comment);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur refuseBooking", ex);
        }
    }

    public Booking cancelBooking(String token, long bookingId) throws RmiRemoteException {
        try {
            return remote().cancelBooking(token, bookingId);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur cancelBooking", ex);
        }
    }

    public Booking getBooking(String token, long bookingId) throws RmiRemoteException {
        try {
            return remote().getBooking(token, bookingId);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur getBooking", ex);
        }
    }

    public List<Booking> getMyBookings(String token) throws RmiRemoteException {
        try {
            return remote().getMyBookings(token);
        } catch (RemoteException ex) {
            throw new RmiRemoteException("Panne RMI sur getMyBookings", ex);
        }
    }

    @Override
    public synchronized void close() {
        this.remote = null;
    }

    /** Exception runtime enveloppant toute panne RMI / metier distante. */
    public static final class RmiRemoteException extends RuntimeException {
        public RmiRemoteException(String message) {
            super(message);
        }

        public RmiRemoteException(String message, Throwable cause) {
            super(message + (cause.getMessage() == null ? "" : " : " + cause.getMessage()), cause);
        }
    }
}
