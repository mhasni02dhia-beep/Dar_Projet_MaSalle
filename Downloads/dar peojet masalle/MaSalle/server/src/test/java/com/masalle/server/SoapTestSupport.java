package com.masalle.server;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Petit client SOAP brut pour les tests : construit l'enveloppe XML a la main et
 * lit la reponse avec DOM. Il ne depend d'aucun stub genere.
 */
final class SoapTestSupport {
    static final String NAMESPACE = "http://soap.masalle.com/";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private SoapTestSupport() {
    }

    static String checkEnvelope(long roomId, String start, String end) {
        return envelope("""
                <r:checkRoomAvailability xmlns:r="%s">
                    <roomId>%d</roomId>
                    <startDateTime>%s</startDateTime>
                    <endDateTime>%s</endDateTime>
                </r:checkRoomAvailability>
                """.formatted(NAMESPACE, roomId, start, end));
    }

    static String bookEnvelope(long roomId, String title, String organizer, int participants,
                               String start, String end) {
        return envelope("""
                <r:bookRoom xmlns:r="%s">
                    <roomId>%d</roomId>
                    <title>%s</title>
                    <organizer>%s</organizer>
                    <participants>%d</participants>
                    <startDateTime>%s</startDateTime>
                    <endDateTime>%s</endDateTime>
                </r:bookRoom>
                """.formatted(NAMESPACE, roomId, title, organizer, participants, start, end));
    }

    static String cancelEnvelope(long bookingId) {
        return envelope("""
                <r:cancelBooking xmlns:r="%s">
                    <bookingId>%d</bookingId>
                </r:cancelBooking>
                """.formatted(NAMESPACE, bookingId));
    }

    private static String envelope(String operation) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                    <soap:Body>
                        %s
                    </soap:Body>
                </soap:Envelope>
                """.formatted(operation);
    }

    static HttpResponse<String> post(String endpoint, String payload) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "\"\"")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    static HttpResponse<String> get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    static Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (ParserConfigurationException | SAXException | IOException ex) {
            throw new IllegalStateException("Reponse XML illisible : " + xml, ex);
        }
    }

    static String text(Document document, String localName) {
        NodeList nodes = document.getElementsByTagNameNS("*", localName);
        if (nodes.getLength() == 0) {
            nodes = document.getElementsByTagName(localName);
        }
        if (nodes.getLength() == 0) {
            return "";
        }
        Node node = nodes.item(0);
        return node.getTextContent() == null ? "" : node.getTextContent().trim();
    }

    static boolean bool(Document document, String localName) {
        return Boolean.parseBoolean(text(document, localName));
    }

    static long number(Document document, String localName) {
        String value = text(document, localName);
        return value.isBlank() ? -1 : Long.parseLong(value);
    }
}
