package com.masalle.server.rest;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Sert l'interface web MaSalle (fichiers statiques du classpath /web).
 * Cela permet d'utiliser l'application depuis un navigateur sans console.
 */
public final class WebStaticHandler implements HttpHandler {
    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("html", "text/html; charset=UTF-8"),
            Map.entry("css", "text/css; charset=UTF-8"),
            Map.entry("js", "application/javascript; charset=UTF-8"),
            Map.entry("json", "application/json; charset=UTF-8"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("png", "image/png"),
            Map.entry("ico", "image/x-icon")
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            send(exchange, 405, "text/plain; charset=UTF-8", "Method Not Allowed".getBytes(StandardCharsets.UTF_8));
            return;
        }

        String path = exchange.getRequestURI().getPath();
        if (path == null || path.isBlank() || "/".equals(path)) {
            path = "/index.html";
        }
        // Securite simple: pas de navigation vers le parent.
        if (path.contains("..") || path.contains("\\")) {
            send(exchange, 400, "text/plain; charset=UTF-8", "Bad Request".getBytes(StandardCharsets.UTF_8));
            return;
        }

        String resourcePath = "/web" + path;
        try (InputStream in = WebStaticHandler.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                // SPA fallback: renvoyer index.html pour les routes inconnues hors /api
                if (!path.contains(".")) {
                    try (InputStream index = WebStaticHandler.class.getResourceAsStream("/web/index.html")) {
                        if (index != null) {
                            byte[] body = index.readAllBytes();
                            send(exchange, 200, "text/html; charset=UTF-8", body);
                            return;
                        }
                    }
                }
                byte[] body = "404 - Page introuvable".getBytes(StandardCharsets.UTF_8);
                send(exchange, 404, "text/plain; charset=UTF-8", body);
                return;
            }
            byte[] body = in.readAllBytes();
            send(exchange, 200, contentType(path), body);
        }
    }

    private String contentType(String path) {
        int dot = path.lastIndexOf('.');
        String ext = dot >= 0 ? path.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        return TYPES.getOrDefault(ext, "application/octet-stream");
    }

    private void send(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Cache-Control", "no-store");
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
