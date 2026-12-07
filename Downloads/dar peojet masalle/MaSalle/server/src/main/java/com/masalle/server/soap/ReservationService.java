package com.masalle.server.soap;

import com.masalle.soap.dto.AvailabilityResult;
import com.masalle.soap.dto.BookingResult;
import com.masalle.soap.dto.OperationResult;
import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;
import jakarta.jws.soap.SOAPBinding;

/**
 * Contrat SOAP de MaSalle (approche "code first", WSDL genere par JAX-WS).
 * Namespace cible : http://soap.masalle.com/
 */
@WebService(name = "ReservationService", targetNamespace = ReservationService.NAMESPACE)
@SOAPBinding(style = SOAPBinding.Style.DOCUMENT, use = SOAPBinding.Use.LITERAL)
public interface ReservationService {
    String NAMESPACE = "http://soap.masalle.com/";

    @WebMethod(operationName = "checkRoomAvailability")
    @WebResult(name = "availability")
    AvailabilityResult checkRoomAvailability(
            @WebParam(name = "roomId") long roomId,
            @WebParam(name = "startDateTime") String startDateTime,
            @WebParam(name = "endDateTime") String endDateTime);

    @WebMethod(operationName = "bookRoom")
    @WebResult(name = "booking")
    BookingResult bookRoom(
            @WebParam(name = "roomId") long roomId,
            @WebParam(name = "title") String title,
            @WebParam(name = "organizer") String organizer,
            @WebParam(name = "participants") int participants,
            @WebParam(name = "startDateTime") String startDateTime,
            @WebParam(name = "endDateTime") String endDateTime);

    @WebMethod(operationName = "cancelBooking")
    @WebResult(name = "cancellation")
    OperationResult cancelBooking(@WebParam(name = "bookingId") long bookingId);
}
