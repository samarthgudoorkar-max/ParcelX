package com.parcelx.model;

/**
 * Encapsulates real-time parcel counts calculated from the SQLite database.
 */
public class DashboardSummary {

    private final int totalParcels;
    private final int receivedCount;
    private final int outForDeliveryCount;
    private final int deliveredCount;
    private final int returnedCount;

    public DashboardSummary(int totalParcels,
                            int receivedCount,
                            int outForDeliveryCount,
                            int deliveredCount,
                            int returnedCount) {
        this.totalParcels = totalParcels;
        this.receivedCount = receivedCount;
        this.outForDeliveryCount = outForDeliveryCount;
        this.deliveredCount = deliveredCount;
        this.returnedCount = returnedCount;
    }

    public int getTotalParcels() {
        return totalParcels;
    }

    public int getReceivedCount() {
        return receivedCount;
    }

    public int getOutForDeliveryCount() {
        return outForDeliveryCount;
    }

    public int getDeliveredCount() {
        return deliveredCount;
    }

    public int getReturnedCount() {
        return returnedCount;
    }

    public int getPendingCount() {
        return receivedCount + outForDeliveryCount;
    }
}
