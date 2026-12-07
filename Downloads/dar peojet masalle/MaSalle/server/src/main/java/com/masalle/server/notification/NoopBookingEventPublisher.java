package com.masalle.server.notification;

import com.masalle.model.Booking;

/**
 * Implementeur neutre : aucune notification n'est envoyee.
 * Utilise par les tests et comme valeur par defaut si RMI est desactive.
 */
public final class NoopBookingEventPublisher implements BookingEventPublisher {

    public static final NoopBookingEventPublisher INSTANCE = new NoopBookingEventPublisher();

    private NoopBookingEventPublisher() {
    }

    @Override
    public void bookingCreated(Booking booking) {
        // Aucun abonne : rien a faire.
    }

    @Override
    public void bookingCancelled(Booking booking) {
        // Aucun abonne : rien a faire.
    }
}
