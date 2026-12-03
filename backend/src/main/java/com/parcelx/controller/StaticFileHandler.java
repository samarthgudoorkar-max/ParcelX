package com.parcelx.controller;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/**
 * Serves static frontend assets (HTML, CSS, compiled JS, and images) from the frontend directory.
 */
public class StaticFileHandler implements HttpHandler {

    private static final Map<String, String> MIME_TYPES = createMimeMap();
    private final Path frontendRoot;

    public StaticFileHandler(String frontendDirPath) {
        this.frontendRoot = Paths.get(frontendDirPath).toAbsolutePath().normalize();
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }

        String requestPath = exchange.getRequestURI().getPath();
        if (requestPath == null || "/".equals(requestPath) || requestPath.isEmpty()
                || "/track".equals(requestPath) || "/track/".equals(requestPath)
                || "/admin".equals(requestPath) || "/admin/".equals(requestPath)
                || "/admin.html".equals(requestPath)) {
            requestPath = "/index.html";
        }

        String relativePath = requestPath.startsWith("/") ? requestPath.substring(1) : requestPath;
        Path resolved = frontendRoot.resolve(relativePath).normalize();

        // Prevent directory traversal outside frontendRoot.
        if (!resolved.startsWith(frontendRoot) || !Files.exists(resolved) || Files.isDirectory(resolved)) {
            sendText(exchange, 404, "404 Not Found");
            return;
        }

        String contentType = resolveContentType(resolved.getFileName().toString());
        byte[] content = Files.readAllBytes(resolved);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");

        if ("HEAD".equals(method)) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }

        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(content);
        }
    }

    private void sendText(HttpExchange exchange, int statusCode, String message) throws IOException {
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String resolveContentType(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot >= 0) {
            String ext = filename.substring(dot + 1).toLowerCase();
            if (MIME_TYPES.containsKey(ext)) {
                return MIME_TYPES.get(ext);
            }
        }
        return "application/octet-stream";
    }

    private static Map<String, String> createMimeMap() {
        Map<String, String> map = new HashMap<>();
        map.put("html", "text/html; charset=utf-8");
        map.put("css", "text/css; charset=utf-8");
        map.put("js", "application/javascript; charset=utf-8");
        map.put("json", "application/json; charset=utf-8");
        map.put("png", "image/png");
        map.put("jpg", "image/jpeg");
        map.put("jpeg", "image/jpeg");
        map.put("svg", "image/svg+xml");
        map.put("ico", "image/x-icon");
        return map;
    }
}
