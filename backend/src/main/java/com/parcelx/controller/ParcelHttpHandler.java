package com.parcelx.controller;

import com.parcelx.exception.DataAccessException;
import com.parcelx.exception.InvalidInputException;
import com.parcelx.exception.InvalidStatusTransitionException;
import com.parcelx.exception.ParcelNotFoundException;
import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelDetails;
import com.parcelx.service.ParcelManager;
import com.parcelx.util.JsonMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * REST-style HTTP controller handling all /api/* endpoints via Java's built-in HttpServer.
 */
public class ParcelHttpHandler implements HttpHandler {

    private static final int MAX_REQUEST_BYTES = 64 * 1024;
    private static final int RECENT_LIMIT = 6;

    private final ParcelManager parcelManager;

    public ParcelHttpHandler(ParcelManager parcelManager) {
        if (parcelManager == null) {
            throw new IllegalArgumentException("ParcelManager must not be null.");
        }
        this.parcelManager = parcelManager;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange.getResponseHeaders());
        String method = exchange.getRequestMethod().toUpperCase();

        if ("OPTIONS".equals(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        String path = exchange.getRequestURI().getPath();
        Map<String, String> queryParams = parseQueryParams(exchange.getRequestURI().getRawQuery());

        try {
            routeRequest(exchange, method, path, queryParams);
        } catch (InvalidInputException e) {
            sendJson(exchange, 400, JsonMapper.toErrorJson(400, "INVALID_INPUT", e.getMessage()));
        } catch (ParcelNotFoundException e) {
            sendJson(exchange, 404, JsonMapper.toErrorJson(404, "PARCEL_NOT_FOUND", e.getMessage()));
        } catch (InvalidStatusTransitionException e) {
            sendJson(exchange, 409, JsonMapper.toErrorJson(409, "INVALID_STATUS_TRANSITION", e.getMessage()));
        } catch (DataAccessException e) {
            sendJson(exchange, 500, JsonMapper.toErrorJson(500, "DATABASE_ERROR", e.getMessage()));
        } catch (Exception e) {
            sendJson(exchange, 500, JsonMapper.toErrorJson(500, "INTERNAL_ERROR", "Unexpected server error."));
        }
    }

    private void routeRequest(HttpExchange exchange,
                              String method,
                              String path,
                              Map<String, String> queryParams) throws IOException {
        if ("/api/dashboard".equals(path) && "GET".equals(method)) {
            handleGetDashboard(exchange);
            return;
        }

        if ("/api/demo/seed".equals(path) && "POST".equals(method)) {
            handleSeedDemoData(exchange);
            return;
        }

        if ("/api/parcels".equals(path)) {
            if ("GET".equals(method)) {
                handleGetAllParcels(exchange, queryParams);
                return;
            }
            if ("POST".equals(method)) {
                handleRegisterParcel(exchange);
                return;
            }
        }

        if ("/api/parcels/pending".equals(path) && "GET".equals(method)) {
            handleGetPendingParcels(exchange);
            return;
        }

        if ("/api/parcels/export".equals(path) && "GET".equals(method)) {
            handleExportCsv(exchange);
            return;
        }

        if (path.startsWith("/api/parcels/")) {
            String remainder = path.substring("/api/parcels/".length());
            if (remainder.endsWith("/status") && "PUT".equals(method)) {
                String rawTrackingId = decodeSegment(
                        remainder.substring(0, remainder.length() - "/status".length())
                );
                handleUpdateStatus(exchange, rawTrackingId);
                return;
            }
            if (!remainder.contains("/") && !remainder.isEmpty() && "GET".equals(method)) {
                String rawTrackingId = decodeSegment(remainder);
                handleGetParcelById(exchange, rawTrackingId);
                return;
            }
        }

        sendJson(exchange, 404, JsonMapper.toErrorJson(404, "ENDPOINT_NOT_FOUND", "API endpoint not found: " + method + " " + path));
    }

    private void handleGetDashboard(HttpExchange exchange) throws IOException {
        DashboardSummary summary = parcelManager.getDashboardSummary();
        List<Parcel> recent = parcelManager.getRecentParcels(RECENT_LIMIT);
        sendJson(exchange, 200, JsonMapper.toDashboardJson(summary, recent));
    }

    private void handleGetAllParcels(HttpExchange exchange, Map<String, String> queryParams) throws IOException {
        String statusFilter = queryParams.getOrDefault("status", "");
        String searchQuery = queryParams.getOrDefault("q", "");
        List<Parcel> parcels = parcelManager.getAllParcels(statusFilter, searchQuery);

        JSONObject response = new JSONObject();
        response.put("count", parcels.size());
        response.put("parcels", JsonMapper.toParcelArray(parcels));
        sendJson(exchange, 200, response);
    }

    private void handleGetPendingParcels(HttpExchange exchange) throws IOException {
        List<Parcel> pending = parcelManager.getPendingDeliveries();
        JSONObject response = new JSONObject();
        response.put("count", pending.size());
        response.put("parcels", JsonMapper.toParcelArray(pending));
        sendJson(exchange, 200, response);
    }

    private void handleRegisterParcel(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        JSONObject payload = JsonMapper.parseObject(body);

        String sender = JsonMapper.getOptionalString(payload, "sender");
        String recipient = JsonMapper.getOptionalString(payload, "recipient");
        String department = JsonMapper.getOptionalString(payload, "department");
        String description = JsonMapper.getOptionalString(payload, "description");

        ParcelDetails created = parcelManager.registerParcel(sender, recipient, department, description);
        JSONObject response = JsonMapper.toParcelDetailsJson(created);
        response.put("message", "Parcel registered successfully with tracking ID " + created.getParcel().getTrackingId() + ".");
        sendJson(exchange, 201, response);
    }

    private void handleGetParcelById(HttpExchange exchange, String trackingId) throws IOException {
        ParcelDetails details = parcelManager.getParcelDetails(trackingId);
        sendJson(exchange, 200, JsonMapper.toParcelDetailsJson(details));
    }

    private void handleUpdateStatus(HttpExchange exchange, String trackingId) throws IOException {
        String body = readRequestBody(exchange);
        JSONObject payload = JsonMapper.parseObject(body);

        String targetStatus = JsonMapper.getOptionalString(payload, "status");
        String remarks = JsonMapper.getOptionalString(payload, "remarks");

        ParcelDetails updated = parcelManager.updateParcelStatus(trackingId, targetStatus, remarks);
        JSONObject response = JsonMapper.toParcelDetailsJson(updated);
        response.put("message", "Parcel " + updated.getParcel().getTrackingId()
                + " updated to '" + updated.getParcel().getStatus().getDisplayName() + "'.");
        sendJson(exchange, 200, response);
    }

    private void handleExportCsv(HttpExchange exchange) throws IOException {
        String csvContent = parcelManager.exportParcelsToCsv();
        byte[] bytes = csvContent.getBytes(StandardCharsets.UTF_8);

        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/csv; charset=utf-8");
        headers.set("Content-Disposition", "attachment; filename=\"parcelx-parcels.csv\"");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void handleSeedDemoData(HttpExchange exchange) throws IOException {
        int seeded = parcelManager.seedDemoData();
        JSONObject response = new JSONObject();
        response.put("seededCount", seeded);
        response.put("message", seeded > 0
                ? "Loaded " + seeded + " sample campus parcels into SQLite."
                : "Sample campus parcels are already present in the database.");
        sendJson(exchange, 200, response);
    }

    private void sendJson(HttpExchange exchange, int statusCode, JSONObject body) throws IOException {
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody();
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[4096];
            int totalBytes = 0;
            int read;
            while ((read = is.read(chunk)) != -1) {
                totalBytes += read;
                if (totalBytes > MAX_REQUEST_BYTES) {
                    throw new InvalidInputException("Request payload exceeds maximum allowed size.");
                }
                buffer.write(chunk, 0, read);
            }
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }

    private Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        String[] pairs = rawQuery.split("&");
        for (String pair : pairs) {
            if (pair.isEmpty()) {
                continue;
            }
            int idx = pair.indexOf('=');
            if (idx >= 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                params.put(key, val);
            } else {
                params.put(URLDecoder.decode(pair, StandardCharsets.UTF_8), "");
            }
        }
        return params;
    }

    private String decodeSegment(String rawSegment) {
        return URLDecoder.decode(rawSegment, StandardCharsets.UTF_8);
    }

    private void addCorsHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, PUT, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");
    }
}
