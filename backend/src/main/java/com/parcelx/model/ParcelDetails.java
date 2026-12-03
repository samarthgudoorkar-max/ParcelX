package com.parcelx.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aggregate view combining a {@link Parcel} and its chronological {@link TrackingEvent} history.
 */
public class ParcelDetails {

    private final Parcel parcel;
    private final List<TrackingEvent> history;

    public ParcelDetails(Parcel parcel, List<TrackingEvent> history) {
        if (parcel == null) {
            throw new IllegalArgumentException("Parcel cannot be null.");
        }
        this.parcel = parcel;
        this.history = history == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(history));
    }

    public Parcel getParcel() {
        return parcel;
    }

    public List<TrackingEvent> getHistory() {
        return history;
    }
}
