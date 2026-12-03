package com.parcelx.exception;

/**
 * Thrown when a parcel cannot be found for the supplied tracking ID.
 */
public class ParcelNotFoundException extends RuntimeException {

    private final String trackingId;

    public ParcelNotFoundException(String trackingId) {
        super("No parcel found with tracking ID: " + trackingId);
        this.trackingId = trackingId;
    }

    public String getTrackingId() {
        return trackingId;
    }
}
