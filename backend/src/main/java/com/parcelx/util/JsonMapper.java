package com.parcelx.util;

import com.parcelx.exception.InvalidInputException;
import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelDetails;
import com.parcelx.model.ParcelStatus;
import com.parcelx.model.TrackingEvent;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Translates domain objects to and from JSON payloads using org.json.
 */
public final class JsonMapper {

    private static final DateTimeFormatter ISO_TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter DISPLAY_TS = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    private JsonMapper() {
    }

    public static JSONObject parseObject(String body) {
        if (body == null || body.trim().isEmpty()) {
            throw new InvalidInputException("Request body must be a valid non-empty JSON object.");
        }
        try {
            return new JSONObject(body);
        } catch (JSONException e) {
            throw new InvalidInputException("Malformed JSON request payload.", e);
        }
    }

    public static String getOptionalString(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) {
            return "";
        }
        Object value = obj.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    public static JSONObject toParcelJson(Parcel parcel) {
        JSONObject json = new JSONObject();
        json.put("trackingId", parcel.getTrackingId());
        json.put("sender", parcel.getSender());
        json.put("recipient", parcel.getRecipient());
        json.put("department", parcel.getDepartment());
        json.put("description", parcel.getDescription());
        json.put("status", parcel.getStatus().getDisplayName());
        json.put("statusKey", parcel.getStatus().name());
        json.put("pending", parcel.isPendingDelivery());
        json.put("terminal", parcel.getStatus().isTerminal());
        json.put("createdAt", formatIso(parcel.getCreatedAt()));
        json.put("updatedAt", formatIso(parcel.getUpdatedAt()));
        json.put("createdAtFormatted", formatDisplay(parcel.getCreatedAt()));
        json.put("updatedAtFormatted", formatDisplay(parcel.getUpdatedAt()));

        JSONArray nextStatuses = new JSONArray();
        for (ParcelStatus allowed : parcel.getStatus().allowedNextStatuses()) {
            nextStatuses.put(allowed.getDisplayName());
        }
        json.put("allowedNextStatuses", nextStatuses);
        return json;
    }

    public static JSONArray toParcelArray(List<Parcel> parcels) {
        JSONArray array = new JSONArray();
        for (Parcel parcel : parcels) {
            array.put(toParcelJson(parcel));
        }
        return array;
    }

    public static JSONObject toTrackingEventJson(TrackingEvent event) {
        JSONObject json = new JSONObject();
        json.put("eventId", event.getEventId());
        json.put("trackingId", event.getTrackingId());
        json.put("previousStatus",
                event.getPreviousStatus() == null ? JSONObject.NULL : event.getPreviousStatus().getDisplayName());
        json.put("newStatus", event.getNewStatus().getDisplayName());
        json.put("eventTimestamp", formatIso(event.getEventTimestamp()));
        json.put("eventTimestampFormatted", formatDisplay(event.getEventTimestamp()));
        json.put("remarks", event.getRemarks());
        return json;
    }

    public static JSONObject toParcelDetailsJson(ParcelDetails details) {
        JSONObject json = new JSONObject();
        json.put("parcel", toParcelJson(details.getParcel()));

        JSONArray historyArray = new JSONArray();
        for (TrackingEvent event : details.getHistory()) {
            historyArray.put(toTrackingEventJson(event));
        }
        json.put("history", historyArray);
        return json;
    }

    public static JSONObject toDashboardJson(DashboardSummary summary, List<Parcel> recentParcels) {
        JSONObject counts = new JSONObject();
        counts.put("total", summary.getTotalParcels());
        counts.put("received", summary.getReceivedCount());
        counts.put("outForDelivery", summary.getOutForDeliveryCount());
        counts.put("delivered", summary.getDeliveredCount());
        counts.put("returned", summary.getReturnedCount());
        counts.put("pending", summary.getPendingCount());

        JSONObject root = new JSONObject();
        root.put("summary", counts);
        root.put("recentParcels", toParcelArray(recentParcels));
        root.put("serverDate", LocalDate.now().toString());
        return root;
    }

    public static JSONObject toErrorJson(int statusCode, String errorCode, String message) {
        JSONObject json = new JSONObject();
        json.put("error", errorCode);
        json.put("message", message);
        json.put("status", statusCode);
        return json;
    }

    private static String formatIso(LocalDateTime dt) {
        return dt.format(ISO_TS);
    }

    private static String formatDisplay(LocalDateTime dt) {
        return dt.format(DISPLAY_TS);
    }
}
