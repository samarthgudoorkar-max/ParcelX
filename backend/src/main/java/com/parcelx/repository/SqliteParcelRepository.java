package com.parcelx.repository;

import com.parcelx.database.DatabaseManager;
import com.parcelx.exception.DataAccessException;
import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelStatus;
import com.parcelx.model.TrackingEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * JDBC implementation of {@link ParcelRepository} backed by SQLite.
 * Uses PreparedStatements, transactions, and try-with-resources throughout.
 */
public class SqliteParcelRepository implements ParcelRepository {

    private static final DateTimeFormatter ISO_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private final DatabaseManager databaseManager;

    public SqliteParcelRepository(DatabaseManager databaseManager) {
        if (databaseManager == null) {
            throw new IllegalArgumentException("DatabaseManager must not be null.");
        }
        this.databaseManager = databaseManager;
    }

    @Override
    public void saveParcelWithInitialEvent(Parcel parcel, TrackingEvent initialEvent) {
        String insertParcelSql =
                "INSERT INTO parcels (tracking_id, sender, recipient, department, description, status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        String insertHistorySql =
                "INSERT INTO tracking_history (tracking_id, previous_status, new_status, event_timestamp, remarks) "
                        + "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = databaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement parcelStmt = conn.prepareStatement(insertParcelSql);
                 PreparedStatement historyStmt = conn.prepareStatement(insertHistorySql)) {

                parcelStmt.setString(1, parcel.getTrackingId());
                parcelStmt.setString(2, parcel.getSender());
                parcelStmt.setString(3, parcel.getRecipient());
                parcelStmt.setString(4, parcel.getDepartment());
                parcelStmt.setString(5, parcel.getDescription());
                parcelStmt.setString(6, parcel.getStatus().getDisplayName());
                parcelStmt.setString(7, formatTimestamp(parcel.getCreatedAt()));
                parcelStmt.setString(8, formatTimestamp(parcel.getUpdatedAt()));
                parcelStmt.executeUpdate();

                bindTrackingEvent(historyStmt, initialEvent);
                historyStmt.executeUpdate();

                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Failed to save parcel " + parcel.getTrackingId() + " to SQLite.", e
            );
        }
    }

    @Override
    public Optional<Parcel> findByTrackingId(String trackingId) {
        String sql =
                "SELECT tracking_id, sender, recipient, department, description, status, created_at, updated_at "
                        + "FROM parcels WHERE tracking_id = ?";

        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, trackingId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapParcel(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Failed to retrieve parcel with tracking ID: " + trackingId, e
            );
        }
    }

    @Override
    public List<Parcel> findAll(ParcelStatus statusFilter, String searchQuery) {
        StringBuilder sql = new StringBuilder(
                "SELECT tracking_id, sender, recipient, department, description, status, created_at, updated_at "
                        + "FROM parcels WHERE 1=1"
        );
        List<String> parameters = new ArrayList<>();

        if (statusFilter != null) {
            sql.append(" AND status = ?");
            parameters.add(statusFilter.getDisplayName());
        }

        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            String likePattern = "%" + searchQuery.trim().toLowerCase(Locale.ROOT) + "%";
            sql.append(" AND (LOWER(tracking_id) LIKE ? OR LOWER(sender) LIKE ? "
                    + "OR LOWER(recipient) LIKE ? OR LOWER(department) LIKE ? OR LOWER(description) LIKE ?)");
            for (int i = 0; i < 5; i++) {
                parameters.add(likePattern);
            }
        }

        sql.append(" ORDER BY created_at DESC, tracking_id ASC");

        List<Parcel> results = new ArrayList<>();
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < parameters.size(); i++) {
                stmt.setString(i + 1, parameters.get(i));
            }

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(mapParcel(rs));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to query parcels from SQLite.", e);
        }
    }

    @Override
    public List<Parcel> findPendingDeliveries() {
        String sql =
                "SELECT tracking_id, sender, recipient, department, description, status, created_at, updated_at "
                        + "FROM parcels WHERE status IN (?, ?) "
                        + "ORDER BY CASE WHEN status = ? THEN 0 ELSE 1 END, created_at ASC";

        List<Parcel> pending = new ArrayList<>();
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, ParcelStatus.RECEIVED.getDisplayName());
            stmt.setString(2, ParcelStatus.OUT_FOR_DELIVERY.getDisplayName());
            stmt.setString(3, ParcelStatus.OUT_FOR_DELIVERY.getDisplayName());

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    pending.add(mapParcel(rs));
                }
            }
            return pending;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to retrieve pending deliveries from SQLite.", e);
        }
    }

    @Override
    public List<Parcel> findRecent(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        String sql =
                "SELECT tracking_id, sender, recipient, department, description, status, created_at, updated_at "
                        + "FROM parcels ORDER BY updated_at DESC, created_at DESC LIMIT ?";

        List<Parcel> recent = new ArrayList<>();
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, safeLimit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    recent.add(mapParcel(rs));
                }
            }
            return recent;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to retrieve recent parcels from SQLite.", e);
        }
    }

    @Override
    public List<TrackingEvent> findHistoryByTrackingId(String trackingId) {
        String sql =
                "SELECT event_id, tracking_id, previous_status, new_status, event_timestamp, remarks "
                        + "FROM tracking_history WHERE tracking_id = ? ORDER BY event_id ASC";

        List<TrackingEvent> history = new ArrayList<>();
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, trackingId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    history.add(mapTrackingEvent(rs));
                }
            }
            return history;
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Failed to retrieve tracking history for: " + trackingId, e
            );
        }
    }

    @Override
    public void updateStatusWithHistory(String trackingId,
                                        ParcelStatus newStatus,
                                        LocalDateTime updatedAt,
                                        TrackingEvent event) {
        String updateParcelSql =
                "UPDATE parcels SET status = ?, updated_at = ? WHERE tracking_id = ?";
        String insertHistorySql =
                "INSERT INTO tracking_history (tracking_id, previous_status, new_status, event_timestamp, remarks) "
                        + "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = databaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement updateStmt = conn.prepareStatement(updateParcelSql);
                 PreparedStatement historyStmt = conn.prepareStatement(insertHistorySql)) {

                updateStmt.setString(1, newStatus.getDisplayName());
                updateStmt.setString(2, formatTimestamp(updatedAt));
                updateStmt.setString(3, trackingId);

                int updatedRows = updateStmt.executeUpdate();
                if (updatedRows == 0) {
                    throw new DataAccessException("Parcel not found during update: " + trackingId);
                }

                bindTrackingEvent(historyStmt, event);
                historyStmt.executeUpdate();

                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Failed to update parcel status for " + trackingId, e
            );
        }
    }

    @Override
    public DashboardSummary getDashboardSummary() {
        String sql =
                "SELECT "
                        + "COUNT(*) AS total_count, "
                        + "COALESCE(SUM(CASE WHEN status = 'Received' THEN 1 ELSE 0 END), 0) AS received_count, "
                        + "COALESCE(SUM(CASE WHEN status = 'Out for Delivery' THEN 1 ELSE 0 END), 0) AS out_count, "
                        + "COALESCE(SUM(CASE WHEN status = 'Delivered' THEN 1 ELSE 0 END), 0) AS delivered_count, "
                        + "COALESCE(SUM(CASE WHEN status = 'Returned' THEN 1 ELSE 0 END), 0) AS returned_count "
                        + "FROM parcels";

        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return new DashboardSummary(
                        rs.getInt("total_count"),
                        rs.getInt("received_count"),
                        rs.getInt("out_count"),
                        rs.getInt("delivered_count"),
                        rs.getInt("returned_count")
                );
            }
            return new DashboardSummary(0, 0, 0, 0, 0);
        } catch (SQLException e) {
            throw new DataAccessException("Failed to compute dashboard summary from SQLite.", e);
        }
    }

    @Override
    public boolean existsByTrackingId(String trackingId) {
        String sql = "SELECT 1 FROM parcels WHERE tracking_id = ? LIMIT 1";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, trackingId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Failed to check tracking ID existence.", e);
        }
    }

    @Override
    public int deleteByTrackingIds(List<String> trackingIds) {
        if (trackingIds == null || trackingIds.isEmpty()) {
            return 0;
        }
        String sql = "DELETE FROM parcels WHERE tracking_id = ?";
        int deleted = 0;
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (String trackingId : trackingIds) {
                stmt.setString(1, trackingId);
                deleted += stmt.executeUpdate();
            }
            return deleted;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to remove legacy seed parcels from SQLite.", e);
        }
    }

    @Override
    public int countAll() {
        String sql = "SELECT COUNT(*) AS cnt FROM parcels";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? rs.getInt("cnt") : 0;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to count parcels.", e);
        }
    }

    private void bindTrackingEvent(PreparedStatement stmt, TrackingEvent event) throws SQLException {
        stmt.setString(1, event.getTrackingId());
        if (event.getPreviousStatus() == null) {
            stmt.setNull(2, Types.VARCHAR);
        } else {
            stmt.setString(2, event.getPreviousStatus().getDisplayName());
        }
        stmt.setString(3, event.getNewStatus().getDisplayName());
        stmt.setString(4, formatTimestamp(event.getEventTimestamp()));
        stmt.setString(5, event.getRemarks());
    }

    private Parcel mapParcel(ResultSet rs) throws SQLException {
        return new Parcel(
                rs.getString("tracking_id"),
                rs.getString("sender"),
                rs.getString("recipient"),
                rs.getString("department"),
                rs.getString("description"),
                ParcelStatus.fromString(rs.getString("status")),
                parseTimestamp(rs.getString("created_at")),
                parseTimestamp(rs.getString("updated_at"))
        );
    }

    private TrackingEvent mapTrackingEvent(ResultSet rs) throws SQLException {
        String prevRaw = rs.getString("previous_status");
        ParcelStatus prevStatus = (prevRaw == null || prevRaw.trim().isEmpty())
                ? null
                : ParcelStatus.fromString(prevRaw);

        return new TrackingEvent(
                rs.getLong("event_id"),
                rs.getString("tracking_id"),
                prevStatus,
                ParcelStatus.fromString(rs.getString("new_status")),
                parseTimestamp(rs.getString("event_timestamp")),
                rs.getString("remarks")
        );
    }

    private String formatTimestamp(LocalDateTime dateTime) {
        return dateTime.format(ISO_FORMAT);
    }

    private LocalDateTime parseTimestamp(String raw) {
        return LocalDateTime.parse(raw, ISO_FORMAT);
    }

    private void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // Best-effort rollback on failed transaction.
        }
    }
}
