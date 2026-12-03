package com.parcelx;

import com.parcelx.controller.ParcelXServer;
import com.parcelx.database.DatabaseManager;
import com.parcelx.exception.InvalidInputException;
import com.parcelx.exception.InvalidStatusTransitionException;
import com.parcelx.exception.ParcelNotFoundException;
import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelDetails;
import com.parcelx.model.ParcelStatus;
import com.parcelx.model.TrackingEvent;
import com.parcelx.repository.ParcelRepository;
import com.parcelx.repository.SqliteParcelRepository;
import com.parcelx.service.ParcelManager;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure Java automated verification suite covering all 16 official PS 01 test cases,
 * SQLite persistence across restarts, idempotent seeding, and REST API endpoints.
 */
public class ParcelXTestSuite {

    private int passed = 0;
    private int failed = 0;

    public static void main(String[] args) throws Exception {
        ParcelXTestSuite suite = new ParcelXTestSuite();
        suite.runAll();
    }

    public void runAll() throws Exception {
        Path tempDir = Files.createTempDirectory("parcelx-tests-");
        Path dbFile = tempDir.resolve("test-parcelx.db");

        try {
            runUnitAndPersistenceTests(dbFile);
            runHttpApiIntegrationTests(tempDir.resolve("api-parcelx.db"));
        } finally {
            deleteDirectoryQuietly(tempDir);
        }

        System.out.println("\n====================================================");
        System.out.println("  ParcelX Test Summary: " + passed + " passed, " + failed + " failed");
        System.out.println("====================================================");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private void runUnitAndPersistenceTests(Path dbFile) {
        DatabaseManager dbManager = new DatabaseManager(dbFile.toString());
        dbManager.initializeSchema();
        ParcelRepository repo = new SqliteParcelRepository(dbManager);
        ParcelManager manager = new ParcelManager(repo);

        // 1. Register a valid parcel
        ParcelDetails p1 = manager.registerParcel(
                "Amazon Campus Desk", "Aarav Sharma", "CSE Block B", "Oscilloscope Probe Kit"
        );
        check("01. Register valid parcel",
                p1.getParcel().getTrackingId().startsWith("PX-")
                        && p1.getParcel().getStatus() == ParcelStatus.RECEIVED
                        && p1.getHistory().size() == 1);

        // 2. Reject an empty sender
        checkThrows("02. Reject empty sender", InvalidInputException.class,
                () -> manager.registerParcel("   ", "Aarav Sharma", "CSE", "Notes"));

        // 3. Reject an empty recipient
        checkThrows("03. Reject empty recipient", InvalidInputException.class,
                () -> manager.registerParcel("BlueDart", "", "CSE", "Notes"));

        // 4. Generate unique tracking IDs
        Set<String> generatedIds = new HashSet<>();
        generatedIds.add(p1.getParcel().getTrackingId());
        for (int i = 0; i < 15; i++) {
            ParcelDetails created = manager.registerParcel(
                    "Sender " + i, "Recipient " + i, "Dept " + i, "Item " + i
            );
            generatedIds.add(created.getParcel().getTrackingId());
        }
        check("04. Generate unique tracking IDs (16 distinct)", generatedIds.size() == 16);

        // 5. Search for an existing tracking ID
        ParcelDetails found = manager.getParcelDetails(p1.getParcel().getTrackingId());
        check("05. Search existing tracking ID",
                found.getParcel().getSender().equals("Amazon Campus Desk")
                        && found.getParcel().getRecipient().equals("Aarav Sharma"));

        // 6. Search for a nonexistent tracking ID
        checkThrows("06. Search nonexistent tracking ID", ParcelNotFoundException.class,
                () -> manager.getParcelDetails("PX-99999999-XXXX"));

        // 7. Update Received to Out for Delivery
        ParcelDetails p1Out = manager.updateParcelStatus(
                p1.getParcel().getTrackingId(), "Out for Delivery", "Dispatched via morning runner"
        );
        check("07. Update Received -> Out for Delivery",
                p1Out.getParcel().getStatus() == ParcelStatus.OUT_FOR_DELIVERY);

        // 8. Update Out for Delivery to Delivered
        ParcelDetails p1Delivered = manager.updateParcelStatus(
                p1.getParcel().getTrackingId(), "Delivered", "Signed by Aarav"
        );
        check("08. Update Out for Delivery -> Delivered",
                p1Delivered.getParcel().getStatus() == ParcelStatus.DELIVERED);

        // 9. Update a parcel to Returned (both from Received and from Out for Delivery)
        ParcelDetails p2 = manager.registerParcel("IEEE", "Neha Kulkarni", "Hostel 4", "Books");
        ParcelDetails p2Returned = manager.updateParcelStatus(
                p2.getParcel().getTrackingId(), "Returned", "Refused at desk"
        );
        ParcelDetails p3 = manager.registerParcel("Lab Supply", "Rohan Verma", "Mech", "Parts");
        manager.updateParcelStatus(p3.getParcel().getTrackingId(), "Out for Delivery", "Out");
        ParcelDetails p3Returned = manager.updateParcelStatus(
                p3.getParcel().getTrackingId(), "Returned", "Recipient unavailable"
        );
        check("09. Update parcels to Returned",
                p2Returned.getParcel().getStatus() == ParcelStatus.RETURNED
                        && p3Returned.getParcel().getStatus() == ParcelStatus.RETURNED);

        // 10. Reject invalid status values
        ParcelDetails p4 = manager.registerParcel("Flipkart", "Meera K", "ECE", "Adapter");
        checkThrows("10. Reject invalid status value", InvalidInputException.class,
                () -> manager.updateParcelStatus(p4.getParcel().getTrackingId(), "LostInSpace", ""));

        // 11. Reject duplicate or invalid status transitions
        checkThrows("11a. Reject duplicate status transition (Received -> Received)",
                InvalidStatusTransitionException.class,
                () -> manager.updateParcelStatus(p4.getParcel().getTrackingId(), "Received", ""));
        checkThrows("11b. Reject skipping Out for Delivery (Received -> Delivered)",
                InvalidStatusTransitionException.class,
                () -> manager.updateParcelStatus(p4.getParcel().getTrackingId(), "Delivered", ""));
        checkThrows("11c. Reject transition out of terminal Delivered state",
                InvalidStatusTransitionException.class,
                () -> manager.updateParcelStatus(p1.getParcel().getTrackingId(), "Returned", ""));
        checkThrows("11d. Reject transition out of terminal Returned state",
                InvalidStatusTransitionException.class,
                () -> manager.updateParcelStatus(p2.getParcel().getTrackingId(), "Out for Delivery", ""));

        // 12, 13, 14. Pending deliveries filter logic
        manager.updateParcelStatus(p4.getParcel().getTrackingId(), "Out for Delivery", "Runner #2");
        List<Parcel> pending = manager.getPendingDeliveries();
        boolean containsDelivered = pending.stream().anyMatch(
                p -> p.getTrackingId().equals(p1.getParcel().getTrackingId()));
        boolean containsReturned = pending.stream().anyMatch(
                p -> p.getTrackingId().equals(p2.getParcel().getTrackingId())
                        || p.getTrackingId().equals(p3.getParcel().getTrackingId()));
        boolean containsOutForDelivery = pending.stream().anyMatch(
                p -> p.getTrackingId().equals(p4.getParcel().getTrackingId()));
        boolean containsReceived = pending.stream().anyMatch(
                p -> p.getStatus() == ParcelStatus.RECEIVED);

        check("12. Delivered parcels excluded from pending deliveries", !containsDelivered);
        check("13. Returned parcels excluded from pending deliveries", !containsReturned);
        check("14. Received & Out for Delivery appear in pending deliveries",
                containsReceived && containsOutForDelivery);

        // 15. Confirm tracking history records every successful status update
        List<TrackingEvent> p1History = manager.getParcelDetails(p1.getParcel().getTrackingId()).getHistory();
        check("15. Tracking history records every status update chronologically",
                p1History.size() == 3
                        && p1History.get(0).getPreviousStatus() == null
                        && p1History.get(0).getNewStatus() == ParcelStatus.RECEIVED
                        && p1History.get(1).getPreviousStatus() == ParcelStatus.RECEIVED
                        && p1History.get(1).getNewStatus() == ParcelStatus.OUT_FOR_DELIVERY
                        && p1History.get(2).getPreviousStatus() == ParcelStatus.OUT_FOR_DELIVERY
                        && p1History.get(2).getNewStatus() == ParcelStatus.DELIVERED);

        // 16. Confirm records remain available after simulated application restart
        DatabaseManager restartedDb = new DatabaseManager(dbFile.toString());
        restartedDb.initializeSchema();
        ParcelManager restartedManager = new ParcelManager(new SqliteParcelRepository(restartedDb));
        ParcelDetails reloaded = restartedManager.getParcelDetails(p1.getParcel().getTrackingId());
        DashboardSummary summaryAfterRestart = restartedManager.getDashboardSummary();
        check("16. Records & history survive application restart",
                reloaded.getParcel().getStatus() == ParcelStatus.DELIVERED
                        && reloaded.getHistory().size() == 3
                        && summaryAfterRestart.getTotalParcels() == 19
                        && summaryAfterRestart.getDeliveredCount() == 1
                        && summaryAfterRestart.getReturnedCount() == 2);

        // 17. Seed all 20 exact predefined IDs & verify idempotency + legacy migration
        Parcel legacyParcel = new Parcel(
                "PX-20261203-DM01", "Old Seed", "Old User", "Dept", "Legacy",
                LocalDateTime.now().withNano(0)
        );
        repo.saveParcelWithInitialEvent(legacyParcel,
                new TrackingEvent("PX-20261203-DM01", null, ParcelStatus.RECEIVED,
                        LocalDateTime.now().withNano(0), "Legacy"));

        int firstSeed = restartedManager.seedDemoData();
        int secondSeed = restartedManager.seedDemoData();
        boolean all20Valid = true;
        Set<String> seenRecipients = new HashSet<>();
        for (String id : ParcelManager.PREDEFINED_TRACKING_IDS) {
            ParcelDetails details = restartedManager.getParcelDetails(id);
            List<TrackingEvent> hist = details.getHistory();
            if (hist.isEmpty() || hist.get(hist.size() - 1).getNewStatus() != details.getParcel().getStatus()) {
                all20Valid = false;
            }
            seenRecipients.add(details.getParcel().getRecipient());
        }
        check("17a. All 20 exact predefined IDs seeded idempotently (20 then 0)",
                firstSeed == 20 && secondSeed == 0 && all20Valid && seenRecipients.size() == 20);
        check("17b. Legacy seed removed while user-created parcels preserved",
                !repo.existsByTrackingId("PX-20261203-DM01")
                        && repo.existsByTrackingId(p1.getParcel().getTrackingId()));
    }

    private void runHttpApiIntegrationTests(Path apiDbFile) throws Exception {
        DatabaseManager db = new DatabaseManager(apiDbFile.toString());
        db.initializeSchema();
        ParcelManager manager = new ParcelManager(new SqliteParcelRepository(db));
        ParcelXServer server = new ParcelXServer(0, manager, "../frontend");
        server.start();

        String baseUrl = "http://127.0.0.1:" + server.getPort();
        HttpClient client = HttpClient.newHttpClient();

        try {
            // POST /api/parcels (201)
            String registerPayload = new JSONObject()
                    .put("sender", "DHL Campus")
                    .put("recipient", "Dr. Kavita Rao")
                    .put("department", "Physics Lab")
                    .put("description", "Optical Lens Set")
                    .toString();

            HttpResponse<String> createRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/parcels"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(registerPayload))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            JSONObject createJson = new JSONObject(createRes.body());
            String trackingId = createJson.getJSONObject("parcel").getString("trackingId");
            check("18a. HTTP POST /api/parcels creates parcel (201)",
                    createRes.statusCode() == 201
                            && "Received".equals(createJson.getJSONObject("parcel").getString("status")));

            // PUT /api/parcels/{id}/status (200)
            HttpResponse<String> updateRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/parcels/" + trackingId + "/status"))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString(
                                    new JSONObject().put("status", "Out for Delivery").toString()))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("18b. HTTP PUT /api/parcels/{id}/status updates status (200)",
                    updateRes.statusCode() == 200
                            && new JSONObject(updateRes.body()).getJSONArray("history").length() == 2);

            // Invalid transition -> 409 Conflict
            HttpResponse<String> conflictRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/parcels/" + trackingId + "/status"))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString(
                                    new JSONObject().put("status", "Out for Delivery").toString()))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("18c. HTTP PUT duplicate transition returns 409 Conflict", conflictRes.statusCode() == 409);

            // GET /api/parcels/pending & /api/dashboard
            HttpResponse<String> dashRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/dashboard")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            JSONObject dashJson = new JSONObject(dashRes.body());
            check("18d. HTTP GET /api/dashboard returns real DB summary",
                    dashRes.statusCode() == 200
                            && dashJson.getJSONObject("summary").getInt("total") == 1
                            && dashJson.getJSONObject("summary").getInt("outForDelivery") == 1);

            // GET nonexistent -> 404
            HttpResponse<String> notFoundRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/parcels/PX-00000000-NONE")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("18e. HTTP GET nonexistent parcel returns 404", notFoundRes.statusCode() == 404);

            // GET /api/parcels/export CSV
            HttpResponse<String> csvRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/parcels/export")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("18f. HTTP GET /api/parcels/export returns CSV",
                    csvRes.statusCode() == 200 && csvRes.body().contains(trackingId));

            // GET / serves Student-Facing Landing Page, /track serves tracking portal, /admin serves Admin Dashboard
            HttpResponse<String> homeRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            HttpResponse<String> trackRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/track")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            HttpResponse<String> adminRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/admin")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            check("18g. HTTP GET / serves unified app defaulting to Student Landing Page",
                    homeRes.statusCode() == 200
                            && homeRes.body().contains("Your Campus Parcel. Every Step, Visible.")
                            && homeRes.body().contains("student-portal-shell"));
            check("18h. HTTP GET /track serves Student Tracking Portal",
                    trackRes.statusCode() == 200
                            && trackRes.body().contains("Enter your tracking ID (e.g. 26951A0001)"));
            check("18i. HTTP GET /admin serves Mailroom Admin Dashboard in same app",
                    adminRes.statusCode() == 200
                            && adminRes.body().contains("Operations Overview")
                            && adminRes.body().contains("route-admin"));

            // Seed all 20 predefined IDs and verify every single ID over HTTP
            manager.seedDemoData();
            boolean all20HttpOk = true;
            for (String id : ParcelManager.PREDEFINED_TRACKING_IDS) {
                HttpResponse<String> res = client.send(
                        HttpRequest.newBuilder(URI.create(baseUrl + "/api/parcels/" + id)).GET().build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                if (res.statusCode() != 200) {
                    all20HttpOk = false;
                    break;
                }
                JSONObject obj = new JSONObject(res.body());
                if (!id.equals(obj.getJSONObject("parcel").getString("trackingId"))
                        || obj.getJSONArray("history").length() == 0) {
                    all20HttpOk = false;
                    break;
                }
            }
            check("18j. HTTP GET /api/parcels/{id} verified for all 20 exact IDs", all20HttpOk);
        } finally {
            server.stop(0);
        }
    }

    private void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            System.err.println("[FAIL] " + name);
        }
    }

    private void checkThrows(String name, Class<? extends Throwable> expectedType, Runnable action) {
        try {
            action.run();
            failed++;
            System.err.println("[FAIL] " + name + " (expected " + expectedType.getSimpleName() + ", but succeeded)");
        } catch (Throwable ex) {
            if (expectedType.isInstance(ex)) {
                passed++;
                System.out.println("[PASS] " + name);
            } else {
                failed++;
                System.err.println("[FAIL] " + name + " (unexpected exception: " + ex.getClass().getSimpleName() + ")");
            }
        }
    }

    private void deleteDirectoryQuietly(Path root) {
        try {
            if (Files.exists(root)) {
                Files.walk(root)
                        .sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (IOException ignored) {
                            }
                        });
            }
        } catch (IOException ignored) {
        }
    }
}
