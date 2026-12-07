package com.masalle.server.rest;

import jakarta.annotation.Priority;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;

/**
 * CORS permissif dev + independant : permet a une app Web servie sur un autre
 * port / un reverse proxy d'appeler l'API. Auth Bearer (pas de cookies cross
 * site). Origine configurable : masalle.cors.origins / MASALLE_CORS_ORIGINS,
 * defaut "*". A restreindre en production.
 */
@Provider
@PreMatching
@Priority(1)
public class CorsFilter implements ContainerRequestFilter, ContainerResponseFilter {

    private static String origin() {
        String value = System.getProperty("masalle.cors.origins");
        if (value == null || value.isBlank()) {
            value = System.getenv("MASALLE_CORS_ORIGINS");
        }
        return value == null || value.isBlank() ? "*" : value.trim();
    }

    @Override
    public void filter(ContainerRequestContext requestContext) {
        if ("OPTIONS".equalsIgnoreCase(requestContext.getMethod())) {
            requestContext.abortWith(Response.ok().build());
        }
    }

    @Override
    public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) {
        var headers = responseContext.getHeaders();
        headers.putSingle("Access-Control-Allow-Origin", origin());
        headers.putSingle("Access-Control-Allow-Methods", "GET,POST,PUT,PATCH,DELETE,OPTIONS");
        headers.putSingle("Access-Control-Allow-Headers", "Authorization, Content-Type, Accept");
        headers.putSingle("Access-Control-Max-Age", "600");
    }
}
