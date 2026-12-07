package com.masalle.server.notification;

import com.masalle.model.Booking;
import com.masalle.model.Room;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Diffuse chaque evenement vers plusieurs transports (RMI hub + JMS publisher...).
 *
 * Semantique best-effort : un delegue en panne ne fait JAMAIS echouer
 * l'operation metier deja validee, ni bloquer les autres delegues. La source
 * de verite durable reste SQLite (notifications persistees + donnees).
 */
public final class CompositeBookingEventPublisher implements BookingEventPublisher {

    private static final Logger LOGGER = Logger.getLogger(CompositeBookingEventPublisher.class.getName());

    private final List<BookingEventPublisher> delegates = new CopyOnWriteArrayList<>();

    public CompositeBookingEventPublisher(BookingEventPublisher... delegates) {
        if (delegates != null) {
            for (BookingEventPublisher delegate : delegates) {
                if (delegate != null) {
                    this.delegates.add(delegate);
                }
            }
        }
    }

    public void add(BookingEventPublisher delegate) {
        if (delegate != null) {
            delegates.add(delegate);
        }
    }

    @Override
    public void bookingCreated(Booking booking) {
        dispatch("bookingCreated", publisher -> publisher.bookingCreated(booking));
    }

    @Override
    public void bookingCancelled(Booking booking) {
        dispatch("bookingCancelled", publisher -> publisher.bookingCancelled(booking));
    }

    @Override
    public void bookingAccepted(Booking booking) {
        dispatch("bookingAccepted", publisher -> publisher.bookingAccepted(booking));
    }

    @Override
    public void bookingRefused(Booking booking) {
        dispatch("bookingRefused", publisher -> publisher.bookingRefused(booking));
    }

    @Override
    public void roomUpdated(Room room) {
        dispatch("roomUpdated", publisher -> publisher.roomUpdated(room));
    }

    private void dispatch(String event, java.util.function.Consumer<BookingEventPublisher> action) {
        for (BookingEventPublisher delegate : delegates) {
            try {
                action.accept(delegate);
            } catch (RuntimeException ex) {
                LOGGER.log(Level.WARNING, "Transport de notification en echec (" + event
                        + ") pour " + delegate.getClass().getSimpleName(), ex);
            }
        }
    }
}
