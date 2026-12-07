package com.masalle.client.api;

import com.masalle.config.AppConfig;
import com.masalle.dto.BookingRequest;
import com.masalle.soap.dto.AvailabilityResult;
import com.masalle.soap.dto.BookingResult;
import com.masalle.soap.dto.OperationResult;
import jakarta.xml.soap.MessageFactory;
import jakarta.xml.soap.SOAPBody;
import jakarta.xml.soap.SOAPConnection;
import jakarta.xml.soap.SOAPConnectionFactory;
import jakarta.xml.soap.SOAPConstants;
import jakarta.xml.soap.SOAPElement;
import jakarta.xml.soap.SOAPEnvelope;
import jakarta.xml.soap.SOAPException;
import jakarta.xml.soap.SOAPFault;
import jakarta.xml.soap.SOAPMessage;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * Client SOAP bas niveau construit avec SAAJ (Jakarta SOAP with Attachments).
 *
 * Il montre le fonctionnement reel de SOAP : construction d'une enveloppe XML,
 * envoi HTTP POST, lecture de la reponse XML. Il ne depend pas de stubs generes.
 */
public class SoapClient {
    public static final String NAMESPACE = "http://soap.masalle.com/";

    private final String endpoint;

    public SoapClient() {
        this(AppConfig.soapUrl());
    }

    public SoapClient(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public AvailabilityResult checkAvailability(long roomId, String startDateTime, String endDateTime) {
        SOAPMessage response = call("checkRoomAvailability", operation -> {
            addText(operation, "roomId", String.valueOf(roomId));
            addText(operation, "startDateTime", startDateTime);
            addText(operation, "endDateTime", endDateTime);
        });
        SOAPBody body = bodyOf(response);
        AvailabilityResult result = new AvailabilityResult();
        result.setAvailable(Boolean.parseBoolean(text(body, "available")));
        result.setRoomId(longValue(body, "roomId"));
        result.setRoomName(text(body, "roomName"));
        result.setCapacity(integerValue(body, "capacity"));
        result.setMessage(text(body, "message"));
        return result;
    }

    public BookingResult bookRoom(BookingRequest request) {
        SOAPMessage response = call("bookRoom", operation -> {
            addText(operation, "roomId", String.valueOf(request.getRoomId()));
            addText(operation, "title", request.getTitle());
            addText(operation, "organizer", request.getOrganizer());
            addText(operation, "participants", String.valueOf(request.getParticipants()));
            addText(operation, "startDateTime", request.getStartDateTime());
            addText(operation, "endDateTime", request.getEndDateTime());
        });
        SOAPBody body = bodyOf(response);
        BookingResult result = new BookingResult();
        result.setSuccess(Boolean.parseBoolean(text(body, "success")));
        result.setBookingId(longValue(body, "bookingId"));
        result.setStatus(text(body, "status"));
        result.setRoomId(longValue(body, "roomId"));
        result.setRoomName(text(body, "roomName"));
        result.setTitle(text(body, "title"));
        result.setOrganizer(text(body, "organizer"));
        result.setParticipants(integerValue(body, "participants"));
        result.setStartDateTime(text(body, "startDateTime"));
        result.setEndDateTime(text(body, "endDateTime"));
        result.setMessage(text(body, "message"));
        return result;
    }

    public OperationResult cancelBooking(long bookingId) {
        SOAPMessage response = call("cancelBooking",
                operation -> addText(operation, "bookingId", String.valueOf(bookingId)));
        SOAPBody body = bodyOf(response);
        OperationResult result = new OperationResult();
        result.setSuccess(Boolean.parseBoolean(text(body, "success")));
        result.setBookingId(longValue(body, "bookingId"));
        result.setStatus(text(body, "status"));
        result.setMessage(text(body, "message"));
        return result;
    }

    /** Verifie que le WSDL repond (utilise par l'indicateur de sante de l'IHM). */
    public boolean isUp() {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint + "?wsdl"))
                    .timeout(Duration.ofSeconds(4))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 && response.body().contains("definitions");
        } catch (Exception ex) {
            return false;
        }
    }

    private SOAPMessage call(String operationName, Consumer<SOAPElement> operationFiller) {
        SOAPConnection connection = null;
        try {
            MessageFactory factory = MessageFactory.newInstance(SOAPConstants.SOAP_1_1_PROTOCOL);
            SOAPMessage message = factory.createMessage();
            SOAPEnvelope envelope = message.getSOAPPart().getEnvelope();
            SOAPBody body = envelope.getBody();
            SOAPElement operation = body.addChildElement(operationName, "r", NAMESPACE);
            operationFiller.accept(operation);
            // Action vide pour un service document/literal wrapped publie par JAX-WS.
            message.getMimeHeaders().setHeader("SOAPAction", "\"\"");

            connection = SOAPConnectionFactory.newInstance().createConnection();
            SOAPMessage response = connection.call(message, endpoint);
            SOAPFault fault = response.getSOAPBody().getFault();
            if (fault != null) {
                throw new ApiException(500, "Fault SOAP : " + fault.getFaultString());
            }
            return response;
        } catch (SOAPException ex) {
            throw new ApiException("Communication SOAP impossible : " + ex.getMessage(), ex);
        } finally {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SOAPException ignored) {
                    // La connexion est de toute facon abandonnee.
                }
            }
        }
    }

    private SOAPBody bodyOf(SOAPMessage message) {
        try {
            return message.getSOAPBody();
        } catch (SOAPException ex) {
            throw new ApiException("Reponse SOAP illisible", ex);
        }
    }

    private void addText(SOAPElement parent, String name, String value) {
        try {
            parent.addChildElement(name).addTextNode(value == null ? "" : value);
        } catch (SOAPException ex) {
            throw new ApiException("Construction du message SOAP impossible", ex);
        }
    }

    private String text(Node root, String localName) {
        Node found = findFirst(root, localName);
        return found == null ? "" : found.getTextContent().trim();
    }

    private Node findFirst(Node node, String localName) {
        if (node.getNodeType() == Node.ELEMENT_NODE
                && (localName.equals(node.getLocalName()) || localName.equals(node.getNodeName()))) {
            return node;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node found = findFirst(children.item(i), localName);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private Long longValue(Node root, String localName) {
        String value = text(root, localName);
        return value.isBlank() ? null : Long.valueOf(value);
    }

    private Integer integerValue(Node root, String localName) {
        String value = text(root, localName);
        return value.isBlank() ? null : Integer.valueOf(value);
    }
}
