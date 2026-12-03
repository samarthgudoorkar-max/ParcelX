package com.parcelx.model;

import com.parcelx.exception.InvalidInputException;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Represents the official lifecycle states of a campus parcel in ParcelX.
 */
public enum ParcelStatus {

    RECEIVED("Received", true, false),
    OUT_FOR_DELIVERY("Out for Delivery", true, false),
    DELIVERED("Delivered", false, true),
    RETURNED("Returned", false, true);

    private final String displayName;
    private final boolean pending;
    private final boolean terminal;

    ParcelStatus(String displayName, boolean pending, boolean terminal) {
        this.displayName = displayName;
        this.pending = pending;
        this.terminal = terminal;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Returns true when the parcel is still awaiting final completion
     * (Received or Out for Delivery).
     */
    public boolean isPending() {
        return pending;
    }

    /**
     * Returns true when the parcel has reached a final terminal state
     * (Delivered or Returned).
     */
    public boolean isTerminal() {
        return terminal;
    }

    /**
     * Returns the set of valid next statuses reachable from this status.
     */
    public Set<ParcelStatus> allowedNextStatuses() {
        switch (this) {
            case RECEIVED:
                return EnumSet.of(OUT_FOR_DELIVERY, RETURNED);
            case OUT_FOR_DELIVERY:
                return EnumSet.of(DELIVERED, RETURNED);
            case DELIVERED:
            case RETURNED:
            default:
                return Collections.emptySet();
        }
    }

    /**
     * Evaluates whether transitioning from the current status to the target status is permitted.
     */
    public boolean canTransitionTo(ParcelStatus nextStatus) {
        if (nextStatus == null || nextStatus == this) {
            return false;
        }
        return allowedNextStatuses().contains(nextStatus);
    }

    /**
     * Parses a user-supplied or stored status string into a {@link ParcelStatus}.
     * Accepts either official display names (e.g., "Out for Delivery") or enum constants.
     */
    public static ParcelStatus fromString(String rawStatus) {
        if (rawStatus == null || rawStatus.trim().isEmpty()) {
            throw new InvalidInputException("Parcel status is required.");
        }
        String normalized = rawStatus.trim();
        for (ParcelStatus status : values()) {
            if (status.displayName.equalsIgnoreCase(normalized)
                    || status.name().equalsIgnoreCase(normalized)) {
                return status;
            }
        }
        throw new InvalidInputException(
                "Invalid parcel status '" + normalized
                        + "'. Allowed values: Received, Out for Delivery, Delivered, Returned."
        );
    }

    @Override
    public String toString() {
        return displayName;
    }
}
