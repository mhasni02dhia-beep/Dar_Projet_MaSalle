package com.masalle.server.soap;

import com.masalle.server.service.BookingService;
import jakarta.xml.ws.Endpoint;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Publie le service SOAP dans le serveur HTTP integre de JAX-WS.
 * Le WSDL est genere automatiquement et accessible sur /ws/reservation?wsdl.
 *
 * Multi-VM : publier sur l'adresse d'ECOUTE (0.0.0.0), tout en exposant
 * l'adresse ANNONCEE (getUrl / WSDL) = IP reelle de la machine. Le contrat
 * WSDL et les operations sont inchanges.
 */
public final class SoapServer {
    private final BookingService bookingService;
    private final String bindUrl;      // ou ecouter (ex. http://0.0.0.0:8081/ws/reservation)
    private final String advertisedUrl; // expose aux clients (ex. http://IP_VM1:8081/ws/reservation)
    private Endpoint endpoint;
    private ExecutorService executor;

    public SoapServer(BookingService bookingService, String url) {
        this(bookingService, url, url);
    }

    public SoapServer(BookingService bookingService, String bindUrl, String advertisedUrl) {
        this.bookingService = bookingService;
        this.bindUrl = bindUrl;
        this.advertisedUrl = advertisedUrl == null ? bindUrl : advertisedUrl;
    }

    public synchronized void start() {
        if (endpoint != null) {
            return;
        }
        executor = Executors.newFixedThreadPool(8, runnable -> {
            Thread thread = new Thread(runnable, "masalle-soap-worker");
            thread.setDaemon(true);
            return thread;
        });
        endpoint = Endpoint.create(new ReservationServiceImpl(bookingService));
        endpoint.setExecutor(executor);
        endpoint.publish(bindUrl);
    }

    public synchronized void stop() {
        if (endpoint != null) {
            endpoint.stop();
            endpoint = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    public String getUrl() {
        return advertisedUrl;
    }

    public String getWsdlUrl() {
        return advertisedUrl + "?wsdl";
    }
}
