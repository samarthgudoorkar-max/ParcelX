package com.parcelx.service;

import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelDetails;
import com.parcelx.model.ParcelStatus;
import com.parcelx.model.TrackingEvent;
import com.parcelx.exception.ParcelNotFoundException;
import com.parcelx.repository.ParcelRepository;
import com.parcelx.util.TrackingIdGenerator;
import com.parcelx.util.ValidationUtil;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Core business service coordinating parcel registration, lifecycle transitions,
 * tracking lookups, pending-delivery queries, CSV export, and controlled sample seeding.
 */
public class ParcelManager {

    public static final List<String> PREDEFINED_TRACKING_IDS = Collections.unmodifiableList(Arrays.asList(
            "26951A0001", "26951A0002", "26951A0003", "26951A0004", "26951A0005",
            "26951A0006", "26951A0007", "26951A0008", "26951A0009", "26951A0010",
            "26951A0011", "26951A0012", "26951A0013", "26951A0014", "26951A0015",
            "26951A0016", "26951A0017", "26951A0018", "26951A0019", "26951A0020"
    ));

    private static final List<String> LEGACY_SEED_IDS = Arrays.asList(
            "PX-20261203-DM01", "PX-20261203-DM02", "PX-20261203-DM03",
            "PX-20261203-DM04", "PX-20261203-DM05", "PX-20261203-DM06"
    );

    private static final DateTimeFormatter DISPLAY_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ParcelRepository repository;
    private final TrackingIdGenerator idGenerator;

    public ParcelManager(ParcelRepository repository) {
        this(repository, new TrackingIdGenerator());
    }

    public ParcelManager(ParcelRepository repository, TrackingIdGenerator idGenerator) {
        if (repository == null) {
            throw new IllegalArgumentException("ParcelRepository must not be null.");
        }
        if (idGenerator == null) {
            throw new IllegalArgumentException("TrackingIdGenerator must not be null.");
        }
        this.repository = repository;
        this.idGenerator = idGenerator;
    }

    /**
     * Validates inputs, generates a unique tracking ID, persists a new parcel in
     * {@link ParcelStatus#RECEIVED} state, and records its initial tracking-history event.
     */
    public ParcelDetails registerParcel(String sender,
                                        String recipient,
                                        String department,
                                        String description) {
        String validSender = ValidationUtil.requireValidName(sender, "Sender");
        String validRecipient = ValidationUtil.requireValidName(recipient, "Recipient");
        String validDepartment = ValidationUtil.validateOptionalText(
                department, "Department", ValidationUtil.MAX_DEPARTMENT_LENGTH
        );
        String validDescription = ValidationUtil.validateOptionalText(
                description, "Description", ValidationUtil.MAX_DESCRIPTION_LENGTH
        );

        String trackingId = idGenerator.generateUniqueId(repository::existsByTrackingId);
        LocalDateTime now = LocalDateTime.now().withNano(0);

        Parcel parcel = new Parcel(
                trackingId,
                validSender,
                validRecipient,
                validDepartment,
                validDescription,
                now
        );

        String initialRemarks = buildInitialRemarks(validDepartment);
        TrackingEvent initialEvent = new TrackingEvent(
                trackingId,
                null,
                ParcelStatus.RECEIVED,
                now,
                initialRemarks
        );

        repository.saveParcelWithInitialEvent(parcel, initialEvent);
        List<TrackingEvent> history = repository.findHistoryByTrackingId(trackingId);
        return new ParcelDetails(parcel, history);
    }

    /**
     * Retrieves a parcel and its full chronological tracking history by tracking ID.
     */
    public ParcelDetails getParcelDetails(String rawTrackingId) {
        String trackingId = ValidationUtil.requireValidTrackingId(rawTrackingId);
        Parcel parcel = repository.findByTrackingId(trackingId)
                .orElseThrow(() -> new ParcelNotFoundException(trackingId));
        List<TrackingEvent> history = repository.findHistoryByTrackingId(trackingId);
        return new ParcelDetails(parcel, history);
    }

    /**
     * Validates and applies a status transition for the specified parcel, persisting both
     * the updated parcel status and a new audit event in tracking_history.
     */
    public ParcelDetails updateParcelStatus(String rawTrackingId,
                                            String rawTargetStatus,
                                            String rawRemarks) {
        String trackingId = ValidationUtil.requireValidTrackingId(rawTrackingId);
        ParcelStatus targetStatus = ParcelStatus.fromString(rawTargetStatus);
        String validRemarks = ValidationUtil.validateOptionalText(
                rawRemarks, "Remarks", ValidationUtil.MAX_REMARKS_LENGTH
        );

        Parcel parcel = repository.findByTrackingId(trackingId)
                .orElseThrow(() -> new ParcelNotFoundException(trackingId));

        ParcelStatus previousStatus = parcel.getStatus();
        LocalDateTime now = LocalDateTime.now().withNano(0);

        parcel.transitionStatus(targetStatus, now);

        String effectiveRemarks = validRemarks.isEmpty()
                ? buildTransitionRemarks(previousStatus, targetStatus)
                : validRemarks;

        TrackingEvent event = new TrackingEvent(
                trackingId,
                previousStatus,
                targetStatus,
                now,
                effectiveRemarks
        );

        repository.updateStatusWithHistory(trackingId, targetStatus, now, event);
        List<TrackingEvent> history = repository.findHistoryByTrackingId(trackingId);
        return new ParcelDetails(parcel, history);
    }

    /**
     * Returns all parcels awaiting delivery (Received or Out for Delivery),
     * excluding Delivered and Returned parcels.
     */
    public List<Parcel> getPendingDeliveries() {
        List<Parcel> candidates = repository.findPendingDeliveries();
        List<Parcel> pending = new ArrayList<>();
        for (Parcel parcel : candidates) {
            if (parcel.isPendingDelivery()) {
                pending.add(parcel);
            }
        }
        return pending;
    }

    /**
     * Returns all parcels filtered optionally by status and/or search keyword.
     */
    public List<Parcel> getAllParcels(String rawStatusFilter, String rawSearchQuery) {
        ParcelStatus statusFilter = null;
        if (rawStatusFilter != null) {
            String trimmed = rawStatusFilter.trim();
            if (!trimmed.isEmpty() && !"ALL".equalsIgnoreCase(trimmed)) {
                statusFilter = ParcelStatus.fromString(trimmed);
            }
        }
        String searchQuery = ValidationUtil.normalizeSearchQuery(rawSearchQuery);
        return repository.findAll(statusFilter, searchQuery);
    }

    /**
     * Returns the most recently updated parcels up to {@code limit}.
     */
    public List<Parcel> getRecentParcels(int limit) {
        return repository.findRecent(limit);
    }

    /**
     * Computes real-time summary metrics from the SQLite repository.
     */
    public DashboardSummary getDashboardSummary() {
        return repository.getDashboardSummary();
    }

    /**
     * Generates an RFC-4180 compliant CSV export of all parcel records.
     */
    public String exportParcelsToCsv() {
        List<Parcel> parcels = repository.findAll(null, "");
        StringBuilder csv = new StringBuilder();
        csv.append("Tracking ID,Sender,Recipient,Department,Description,Status,Created At,Updated At\n");

        for (Parcel parcel : parcels) {
            csv.append(escapeCsv(parcel.getTrackingId())).append(',')
                    .append(escapeCsv(parcel.getSender())).append(',')
                    .append(escapeCsv(parcel.getRecipient())).append(',')
                    .append(escapeCsv(parcel.getDepartment())).append(',')
                    .append(escapeCsv(parcel.getDescription())).append(',')
                    .append(escapeCsv(parcel.getStatus().getDisplayName())).append(',')
                    .append(escapeCsv(parcel.getCreatedAt().format(DISPLAY_TIMESTAMP))).append(',')
                    .append(escapeCsv(parcel.getUpdatedAt().format(DISPLAY_TIMESTAMP)))
                    .append('\n');
        }
        return csv.toString();
    }

    /**
     * Migrates away legacy seed IDs (without touching user-created parcels) and
     * idempotently seeds all 20 exact predefined demo parcels (26951A0001 to 26951A0020).
     *
     * @return number of newly seeded parcels
     */
    public int seedDemoData() {
        repository.deleteByTrackingIds(LEGACY_SEED_IDS);

        int insertedCount = 0;
        LocalDateTime baseTime = LocalDateTime.now().withNano(0).minusHours(36);
        List<SeedSpec> specs = buildPredefinedSpecs();

        for (int i = 0; i < specs.size(); i++) {
            SeedSpec spec = specs.get(i);
            insertedCount += seedFromSpec(spec, baseTime.plusHours(i));
        }
        return insertedCount;
    }

    private List<SeedSpec> buildPredefinedSpecs() {
        return Arrays.asList(
                new SeedSpec("26951A0001", "Amazon Campus Locker Hub", "Aarav Sharma", "CSE — Block B, Room 204",
                        "Embedded Systems Lab Kit & USB Logic Analyzer", ParcelStatus.RECEIVED,
                        "Received at Main Gate Mailroom Desk."),
                new SeedSpec("26951A0002", "IEEE Student Publications", "Dr. Meera Krishnan", "ECE Faculty Wing",
                        "Conference Proceedings Box (2 Copies)", ParcelStatus.OUT_FOR_DELIVERY,
                        "Dispatched via North Campus Runner."),
                new SeedSpec("26951A0003", "Central Instrumentation Facility", "Rohan Verma", "Mechanical Workshop",
                        "Precision Caliper Calibration Certificate", ParcelStatus.DELIVERED,
                        "Signed and collected at Mechanical Workshop."),
                new SeedSpec("26951A0004", "BlueDart Express Courier", "Neha Kulkarni", "Hostel 4 — Room 312",
                        "Academic Textbook Bundle", ParcelStatus.RETURNED,
                        "Recipient unavailable after 3 delivery attempts; returned to sender."),
                new SeedSpec("26951A0005", "University Examination Cell", "Prof. S. Venkatraman", "Admin Block — Room 108",
                        "Sealed Question Paper Evaluation Packets", ParcelStatus.RECEIVED,
                        "Logged into priority security shelf."),
                new SeedSpec("26951A0006", "Robotics & IoT Club", "Ananya Iyer", "Innovation Hub — Lab 2",
                        "LiPo Battery Pack & Brushless Motors", ParcelStatus.OUT_FOR_DELIVERY,
                        "Out with Afternoon Campus Courier Cart."),
                new SeedSpec("26951A0007", "Flipkart Academic Store", "Karthik Reddy", "Hostel 2 — Room 118",
                        "Scientific Graphing Calculator FX-991CW", ParcelStatus.DELIVERED,
                        "Collected by student with campus ID verification."),
                new SeedSpec("26951A0008", "Delhivery Surface Logistics", "Siddharth Joshi", "Hostel 1 — Room 205",
                        "Mechanical Keyboard & Wrist Rest", ParcelStatus.RETURNED,
                        "Package refused at hostel gate; returned to courier."),
                new SeedSpec("26951A0009", "National Digital Library Desk", "Divya Menon", "Central Library — Desk 4",
                        "Rare Archive Microfilm Reference Binder", ParcelStatus.RECEIVED,
                        "Checked in at Main Mailroom Intake Counter."),
                new SeedSpec("26951A0010", "Texas Instruments Univ. Program", "Pranav Deshmukh", "VLSI Design Lab",
                        "MSP430 LaunchPad Development Boards (5x)", ParcelStatus.OUT_FOR_DELIVERY,
                        "Assigned to Academic Block B courier trolley."),
                new SeedSpec("26951A0011", "DTDC Priority Air", "Ishita Chatterjee", "Biotechnology Dept.",
                        "Sterile Pipette Tip Racks (Sealed Box)", ParcelStatus.DELIVERED,
                        "Handed over to Biotech Lab Assistant."),
                new SeedSpec("26951A0012", "Myntra Campus Express", "Rahul Nair", "Hostel 5 — Room 409",
                        "Convocation Blazer & Formal Attire", ParcelStatus.RETURNED,
                        "Incorrect hostel wing listed; returned for re-dispatch."),
                new SeedSpec("26951A0013", "Springer Nature India", "Dr. Arvind Kulkarni", "Mathematics Dept. — 302",
                        "Discrete Mathematics Reference Volumes", ParcelStatus.RECEIVED,
                        "Logged at Campus Mailroom; notification queued."),
                new SeedSpec("26951A0014", "Autodesk Education Partner", "Tanvi Bansal", "Architecture Studio 1",
                        "Drafting Scale Kit & Plotter Paper Rolls", ParcelStatus.OUT_FOR_DELIVERY,
                        "En route to Architecture Block reception."),
                new SeedSpec("26951A0015", "Bosch Rexroth Training Hub", "Aditya Malhotra", "Mechatronics Bay",
                        "Pneumatic Valve Sensor Module", ParcelStatus.DELIVERED,
                        "Signed by Mechatronics Lab Coordinator."),
                new SeedSpec("26951A0016", "Oxford University Press", "Prof. Rekha Subramanian", "Humanities Block",
                        "Technical Communication Course Readers", ParcelStatus.DELIVERED,
                        "Delivered to Humanities Department office."),
                new SeedSpec("26951A0017", "Raspberry Pi Approved Reseller", "Nikhil Gowda", "AI & Data Science Lab",
                        "Raspberry Pi 5 8GB Boards & Active Coolers", ParcelStatus.RECEIVED,
                        "Awaiting afternoon dispatch batch."),
                new SeedSpec("26951A0018", "FedEx Campus Priority", "Shreya Sen", "Chemical Engineering Dept.",
                        "pH Electrode Calibration Buffer Kit", ParcelStatus.OUT_FOR_DELIVERY,
                        "Out with South Campus delivery runner."),
                new SeedSpec("26951A0019", "NPTEL Examination Office", "Varun Tiwari", "CSE — Block A, Room 114",
                        "Topper Merit Certificate & Medal Envelope", ParcelStatus.DELIVERED,
                        "Collected in person at Student Mail Counter."),
                new SeedSpec("26951A0020", "India Post Speed Post", "Pooja Deshpande", "Hostel 3 — Room 221",
                        "Passport Renewal & Official Transcripts", ParcelStatus.DELIVERED,
                        "Delivered with recipient signature on file.")
        );
    }

    private int seedFromSpec(SeedSpec spec, LocalDateTime t1) {
        if (repository.existsByTrackingId(spec.trackingId)) {
            return 0;
        }
        Parcel parcel = new Parcel(
                spec.trackingId, spec.sender, spec.recipient, spec.department, spec.description, t1
        );
        TrackingEvent initial = new TrackingEvent(
                spec.trackingId, null, ParcelStatus.RECEIVED, t1,
                spec.targetStatus == ParcelStatus.RECEIVED
                        ? spec.finalRemarks
                        : "Parcel received and logged at Campus Mailroom."
        );
        repository.saveParcelWithInitialEvent(parcel, initial);

        if (spec.targetStatus == ParcelStatus.RECEIVED) {
            return 1;
        }

        LocalDateTime t2 = t1.plusHours(2);
        if (spec.targetStatus == ParcelStatus.OUT_FOR_DELIVERY) {
            parcel.transitionStatus(ParcelStatus.OUT_FOR_DELIVERY, t2);
            repository.updateStatusWithHistory(
                    spec.trackingId, ParcelStatus.OUT_FOR_DELIVERY, t2,
                    new TrackingEvent(spec.trackingId, ParcelStatus.RECEIVED, ParcelStatus.OUT_FOR_DELIVERY, t2, spec.finalRemarks)
            );
            return 1;
        }

        // Delivered or Returned after dispatch
        parcel.transitionStatus(ParcelStatus.OUT_FOR_DELIVERY, t2);
        repository.updateStatusWithHistory(
                spec.trackingId, ParcelStatus.OUT_FOR_DELIVERY, t2,
                new TrackingEvent(spec.trackingId, ParcelStatus.RECEIVED, ParcelStatus.OUT_FOR_DELIVERY, t2,
                        "Dispatched via Campus Mailroom courier.")
        );

        LocalDateTime t3 = t2.plusHours(3);
        parcel.transitionStatus(spec.targetStatus, t3);
        repository.updateStatusWithHistory(
                spec.trackingId, spec.targetStatus, t3,
                new TrackingEvent(spec.trackingId, ParcelStatus.OUT_FOR_DELIVERY, spec.targetStatus, t3, spec.finalRemarks)
        );
        return 1;
    }

    private static final class SeedSpec {
        final String trackingId;
        final String sender;
        final String recipient;
        final String department;
        final String description;
        final ParcelStatus targetStatus;
        final String finalRemarks;

        SeedSpec(String trackingId, String sender, String recipient, String department,
                 String description, ParcelStatus targetStatus, String finalRemarks) {
            this.trackingId = trackingId;
            this.sender = sender;
            this.recipient = recipient;
            this.department = department;
            this.description = description;
            this.targetStatus = targetStatus;
            this.finalRemarks = finalRemarks;
        }
    }

    private String buildInitialRemarks(String department) {
        if (department.isEmpty()) {
            return "Parcel registered at Campus Mailroom.";
        }
        return "Parcel registered at Campus Mailroom for " + department + ".";
    }

    private String buildTransitionRemarks(ParcelStatus from, ParcelStatus to) {
        return "Status updated from " + from.getDisplayName() + " to " + to.getDisplayName() + ".";
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
