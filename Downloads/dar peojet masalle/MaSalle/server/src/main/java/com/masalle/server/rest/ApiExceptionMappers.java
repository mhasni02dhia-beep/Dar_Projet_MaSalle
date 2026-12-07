package com.masalle.server.rest;

import com.masalle.dto.ErrorResponse;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.ForbiddenException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.UnauthorizedException;
import com.masalle.server.service.exception.ValidationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Mappers JAX-RS : traduisent les exceptions metier en codes HTTP normalises
 * et en JSON ErrorResponse. Cela evite de repeter des try/catch dans les ressources.
 */
public final class ApiExceptionMappers {
    private static final Logger LOGGER = Logger.getLogger(ApiExceptionMappers.class.getName());

    private ApiExceptionMappers() {
    }

    private static Response json(Response.Status status, String code, String message) {
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(new ErrorResponse(status.getStatusCode(), code, message))
                .build();
    }

    @Provider
    public static class ValidationMapper implements ExceptionMapper<ValidationException> {
        @Override
        public Response toResponse(ValidationException exception) {
            return json(Response.Status.BAD_REQUEST, "VALIDATION_ERROR", exception.getMessage());
        }
    }

    @Provider
    public static class UnauthorizedMapper implements ExceptionMapper<UnauthorizedException> {
        @Override
        public Response toResponse(UnauthorizedException exception) {
            return json(Response.Status.UNAUTHORIZED, "UNAUTHORIZED", exception.getMessage());
        }
    }

    @Provider
    public static class ForbiddenMapper implements ExceptionMapper<ForbiddenException> {
        @Override
        public Response toResponse(ForbiddenException exception) {
            return json(Response.Status.FORBIDDEN, "FORBIDDEN", exception.getMessage());
        }
    }

    @Provider
    public static class NotFoundMapper implements ExceptionMapper<NotFoundException> {
        @Override
        public Response toResponse(NotFoundException exception) {
            return json(Response.Status.NOT_FOUND, "NOT_FOUND", exception.getMessage());
        }
    }

    @Provider
    public static class ConflictMapper implements ExceptionMapper<ConflictException> {
        @Override
        public Response toResponse(ConflictException exception) {
            return json(Response.Status.CONFLICT, "CONFLICT", exception.getMessage());
        }
    }

    @Provider
    public static class IllegalArgumentExceptionMapper implements ExceptionMapper<IllegalArgumentException> {
        @Override
        public Response toResponse(IllegalArgumentException exception) {
            return json(Response.Status.BAD_REQUEST, "INVALID_VALUE",
                    "Valeur invalide : " + exception.getMessage());
        }
    }

    @Provider
    public static class GenericMapper implements ExceptionMapper<Throwable> {
        @Override
        public Response toResponse(Throwable exception) {
            LOGGER.log(Level.SEVERE, "Erreur non geree dans l'API REST", exception);
            return json(Response.Status.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                    "Une erreur interne est survenue. Consultez les logs du serveur.");
        }
    }
}
