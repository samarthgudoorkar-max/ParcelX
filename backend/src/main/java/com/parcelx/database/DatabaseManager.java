package com.parcelx.database;

import com.parcelx.exception.DataAccessException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manages SQLite JDBC connections and automatic database schema initialization.
 */
public class DatabaseManager {

    private static final String JDBC_PREFIX = "jdbc:sqlite:";
    private final Path databasePath;
    private final String jdbcUrl;

    static {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(
                    "SQLite JDBC driver not found on classpath. Add sqlite-jdbc JAR to backend/lib.", e
            );
        }
    }

    public DatabaseManager(String databaseFilePath) {
        if (databaseFilePath == null || databaseFilePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Database file path must not be empty.");
        }
        this.databasePath = Paths.get(databaseFilePath).toAbsolutePath().normalize();
        this.jdbcUrl = JDBC_PREFIX + this.databasePath;
        ensureParentDirectoryExists();
    }

    private void ensureParentDirectoryExists() {
        Path parent = databasePath.getParent();
        if (parent != null && !Files.exists(parent)) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new DataAccessException(
                        "Failed to create database directory: " + parent, e
                );
            }
        }
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    /**
     * Opens a JDBC connection to the SQLite file with foreign-key enforcement enabled.
     */
    public Connection getConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement pragmaStmt = connection.createStatement()) {
            pragmaStmt.execute("PRAGMA foreign_keys = ON;");
            pragmaStmt.execute("PRAGMA busy_timeout = 5000;");
        }
        return connection;
    }

    /**
     * Creates the required SQLite tables and indexes if they do not already exist.
     */
    public void initializeSchema() {
        String createParcelsTable =
                "CREATE TABLE IF NOT EXISTS parcels ("
                        + "tracking_id TEXT PRIMARY KEY, "
                        + "sender TEXT NOT NULL, "
                        + "recipient TEXT NOT NULL, "
                        + "department TEXT NOT NULL DEFAULT '', "
                        + "description TEXT NOT NULL DEFAULT '', "
                        + "status TEXT NOT NULL CHECK (status IN ('Received', 'Out for Delivery', 'Delivered', 'Returned')), "
                        + "created_at TEXT NOT NULL, "
                        + "updated_at TEXT NOT NULL"
                        + ");";

        String createHistoryTable =
                "CREATE TABLE IF NOT EXISTS tracking_history ("
                        + "event_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "tracking_id TEXT NOT NULL, "
                        + "previous_status TEXT, "
                        + "new_status TEXT NOT NULL CHECK (new_status IN ('Received', 'Out for Delivery', 'Delivered', 'Returned')), "
                        + "event_timestamp TEXT NOT NULL, "
                        + "remarks TEXT NOT NULL DEFAULT '', "
                        + "FOREIGN KEY (tracking_id) REFERENCES parcels(tracking_id) ON DELETE CASCADE"
                        + ");";

        String createParcelStatusIdx =
                "CREATE INDEX IF NOT EXISTS idx_parcels_status ON parcels(status);";
        String createParcelCreatedIdx =
                "CREATE INDEX IF NOT EXISTS idx_parcels_created_at ON parcels(created_at DESC);";
        String createHistoryTrackingIdx =
                "CREATE INDEX IF NOT EXISTS idx_history_tracking_id ON tracking_history(tracking_id, event_id);";

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createParcelsTable);
            stmt.execute(createHistoryTable);
            stmt.execute(createParcelStatusIdx);
            stmt.execute(createParcelCreatedIdx);
            stmt.execute(createHistoryTrackingIdx);
        } catch (SQLException e) {
            throw new DataAccessException("Failed to initialize SQLite database schema.", e);
        }
    }
}
