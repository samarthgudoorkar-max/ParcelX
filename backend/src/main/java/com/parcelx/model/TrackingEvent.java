package com.parcelx.model;

import com.parcelx.exception.InvalidInputException;

import java.time.LocalDateTime;

/**
 * Immutable audit record representing a single status milestone in a parcel's tracking timeline.
 */
public class TrackingEvent {

    private final long eventId;
    private final String trackingId;
    private final ParcelStatus previousStatus;
    private final ParcelStatus newStatus;
    private final LocalDateTime eventTimestamp;
    private final String remarks;

    /**
     * Constructor for creating a new unsaved tracking event (eventId assigned by SQLite).
     */
    public TrackingEvent(String trackingId,
                         ParcelStatus previousStatus,
                         ParcelStatus newStatus,
                         LocalDateTime eventTimestamp,
                         String remarks) {
        this(0L, trackingId, previousStatus, newStatus, eventTimestamp, remarks);
    }

    /**
     * Full constructor for reconstructing a persisted tracking event from SQLite.
     */
    public TrackingEvent(long eventId,
                         String trackingId,
                         ParcelStatus previousStatus,
                         ParcelStatus newStatus,
                         LocalDateTime eventTimestamp,
                         String remarks) {
        if (trackingId == null || trackingId.trim().isEmpty()) {
            throw new InvalidInputException("Tracking event requires a valid tracking ID.");
        }
        if (newStatus == null) {
            throw new InvalidInputException("Tracking event requires a new status.");
        }
        if (eventTimestamp == null) {
            throw new InvalidInputException("Tracking event requires a timestamp.");
        }

        this.eventId = eventId;
        this.trackingId = trackingId.trim();
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.eventTimestamp = eventTimestamp;
        this.remarks = remarks == null ? "" : remarks.trim();
    }

    public long getEventId() {
        return eventId;
    }

    public String getTrackingId() {
        return trackingId;
    }

    public ParcelStatus getPreviousStatus() {
        return previousStatus;
    }

    public ParcelStatus getNewStatus() {
        return newStatus;
    }

    public LocalDateTime getEventTimestamp() {
        return eventTimestamp;
    }

    public String getRemarks() {
        return remarks;
    }
}
