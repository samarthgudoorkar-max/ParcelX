package com.parcelx.model;

import com.parcelx.exception.InvalidInputException;
import com.parcelx.exception.InvalidStatusTransitionException;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Core domain entity representing a campus mailroom parcel.
 * All fields are encapsulated and mutations are validated through domain methods.
 */
public class Parcel {

    private final String trackingId;
    private final String sender;
    private final String recipient;
    private final String department;
    private final String description;
    private ParcelStatus status;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * Constructs a newly registered parcel with initial status {@link ParcelStatus#RECEIVED}.
     */
    public Parcel(String trackingId,
                  String sender,
                  String recipient,
                  String department,
                  String description,
                  LocalDateTime createdAt) {
        this(
                trackingId,
                sender,
                recipient,
                department,
                description,
                ParcelStatus.RECEIVED,
                createdAt,
                createdAt
        );
    }

    /**
     * Full constructor used when reconstructing persisted parcel records from SQLite.
     */
    public Parcel(String trackingId,
                  String sender,
                  String recipient,
                  String department,
                  String description,
                  ParcelStatus status,
                  LocalDateTime createdAt,
                  LocalDateTime updatedAt) {
        if (trackingId == null || trackingId.trim().isEmpty()) {
            throw new InvalidInputException("Tracking ID cannot be empty.");
        }
        if (sender == null || sender.trim().isEmpty()) {
            throw new InvalidInputException("Sender cannot be empty.");
        }
        if (recipient == null || recipient.trim().isEmpty()) {
            throw new InvalidInputException("Recipient cannot be empty.");
        }
        if (status == null) {
            throw new InvalidInputException("Parcel status cannot be null.");
        }
        if (createdAt == null || updatedAt == null) {
            throw new InvalidInputException("Parcel timestamps cannot be null.");
        }

        this.trackingId = trackingId.trim();
        this.sender = sender.trim();
        this.recipient = recipient.trim();
        this.department = department == null ? "" : department.trim();
        this.description = description == null ? "" : description.trim();
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getTrackingId() {
        return trackingId;
    }

    public String getSender() {
        return sender;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getDepartment() {
        return department;
    }

    public String getDescription() {
        return description;
    }

    public ParcelStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Returns true if the parcel is currently awaiting delivery.
     */
    public boolean isPendingDelivery() {
        return status.isPending();
    }

    /**
     * Controlled status transition method enforcing the ParcelX lifecycle rules.
     */
    public void transitionStatus(ParcelStatus targetStatus, LocalDateTime transitionTime) {
        if (targetStatus == null) {
            throw new InvalidInputException("Target status must not be null.");
        }
        if (transitionTime == null) {
            throw new InvalidInputException("Transition timestamp must not be null.");
        }
        if (this.status == targetStatus) {
            throw new InvalidStatusTransitionException(
                    "Parcel " + trackingId + " is already in status '" + status.getDisplayName() + "'."
            );
        }
        if (!this.status.canTransitionTo(targetStatus)) {
            throw new InvalidStatusTransitionException(
                    "Cannot transition parcel " + trackingId + " from '"
                            + this.status.getDisplayName() + "' to '"
                            + targetStatus.getDisplayName() + "'."
            );
        }
        this.status = targetStatus;
        this.updatedAt = transitionTime;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Parcel)) {
            return false;
        }
        Parcel other = (Parcel) o;
        return Objects.equals(trackingId, other.trackingId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(trackingId);
    }

    @Override
    public String toString() {
        return "Parcel{"
                + "trackingId='" + trackingId + '\''
                + ", sender='" + sender + '\''
                + ", recipient='" + recipient + '\''
                + ", status=" + status.getDisplayName()
                + '}';
    }
}
