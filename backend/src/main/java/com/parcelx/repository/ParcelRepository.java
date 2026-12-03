package com.parcelx.repository;

import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelStatus;
import com.parcelx.model.TrackingEvent;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for storing and querying campus parcels and tracking events.
 */
public interface ParcelRepository {

    void saveParcelWithInitialEvent(Parcel parcel, TrackingEvent initialEvent);

    Optional<Parcel> findByTrackingId(String trackingId);

    List<Parcel> findAll(ParcelStatus statusFilter, String searchQuery);

    List<Parcel> findPendingDeliveries();

    List<Parcel> findRecent(int limit);

    List<TrackingEvent> findHistoryByTrackingId(String trackingId);

    void updateStatusWithHistory(String trackingId,
                                 ParcelStatus newStatus,
                                 LocalDateTime updatedAt,
                                 TrackingEvent event);

    DashboardSummary getDashboardSummary();

    boolean existsByTrackingId(String trackingId);

    int deleteByTrackingIds(List<String> trackingIds);

    int countAll();
}
