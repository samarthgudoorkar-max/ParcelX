package com.parcelx;

import com.parcelx.controller.ConsoleCliRunner;
import com.parcelx.controller.ParcelXServer;
import com.parcelx.database.DatabaseManager;
import com.parcelx.repository.ParcelRepository;
import com.parcelx.repository.SqliteParcelRepository;
import com.parcelx.service.ParcelManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Application entry point for ParcelX — Smart Campus Parcel Management System.
 */
public class Main {

    private static final int DEFAULT_PORT = 8080;
    private static final String DEFAULT_DB_PATH = "data/parcelx.db";

    public static void main(String[] args) {
        int port = resolvePort(args);
        String dbPath = resolveArgValue(args, "--db=", DEFAULT_DB_PATH);
        String frontendDir = resolveFrontendDirectory(args);
        boolean skipSeed = hasFlag(args, "--no-seed");

        DatabaseManager databaseManager = new DatabaseManager(dbPath);
        databaseManager.initializeSchema();

        ParcelRepository repository = new SqliteParcelRepository(databaseManager);
        ParcelManager parcelManager = new ParcelManager(repository);

        if (!skipSeed) {
            int seeded = parcelManager.seedDemoData();
            if (seeded > 0) {
                System.out.println("[ParcelX] Predefined campus parcels seeded (" + seeded + " records).");
            }
        }

        if (hasFlag(args, "--cli")) {
            new ConsoleCliRunner(parcelManager).run();
            return;
        }

        try {
            ParcelXServer server = new ParcelXServer(port, parcelManager, frontendDir);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("\n[ParcelX] Shutting down HTTP server...");
                server.stop(1);
            }));

            server.start();
            System.out.println("====================================================");
            System.out.println("  ParcelX — Smart Campus Parcel Management System");
            System.out.println("  Web UI  : http://localhost:" + server.getPort());
            System.out.println("  API Base: http://localhost:" + server.getPort() + "/api");
            System.out.println("  SQLite  : " + databaseManager.getDatabasePath());
            System.out.println("  Frontend: " + Paths.get(frontendDir).toAbsolutePath().normalize());
            System.out.println("====================================================");
        } catch (IOException e) {
            System.err.println("[ParcelX] Failed to start HTTP server on port " + port + ": " + e.getMessage());
            System.exit(1);
        }
    }

    private static int resolvePort(String[] args) {
        String rawPort = resolveArgValue(args, "--port=", System.getenv("PORT"));
        if (rawPort == null || rawPort.trim().isEmpty()) {
            return DEFAULT_PORT;
        }
        try {
            int parsed = Integer.parseInt(rawPort.trim());
            if (parsed < 0 || parsed > 65535) {
                throw new IllegalArgumentException("Port out of range");
            }
            return parsed;
        } catch (IllegalArgumentException e) {
            System.err.println("[ParcelX] Invalid port '" + rawPort + "'; falling back to " + DEFAULT_PORT);
            return DEFAULT_PORT;
        }
    }

    private static String resolveFrontendDirectory(String[] args) {
        String explicit = resolveArgValue(args, "--frontend=", null);
        if (explicit != null && !explicit.isEmpty()) {
            return explicit;
        }
        Path siblingFrontend = Paths.get("../frontend").normalize();
        if (Files.isDirectory(siblingFrontend)) {
            return siblingFrontend.toString();
        }
        Path childFrontend = Paths.get("frontend").normalize();
        if (Files.isDirectory(childFrontend)) {
            return childFrontend.toString();
        }
        return siblingFrontend.toString();
    }

    private static String resolveArgValue(String[] args, String prefix, String defaultValue) {
        for (String arg : args) {
            if (arg != null && arg.startsWith(prefix)) {
                return arg.substring(prefix.length()).trim();
            }
        }
        return defaultValue;
    }

    private static boolean hasFlag(String[] args, String flag) {
        for (String arg : args) {
            if (flag.equals(arg)) {
                return true;
            }
        }
        return false;
    }
}
