package com.parcelx.controller;

import com.parcelx.exception.InvalidInputException;
import com.parcelx.exception.InvalidStatusTransitionException;
import com.parcelx.exception.ParcelNotFoundException;
import com.parcelx.model.DashboardSummary;
import com.parcelx.model.Parcel;
import com.parcelx.model.ParcelDetails;
import com.parcelx.model.TrackingEvent;
import com.parcelx.service.ParcelManager;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;

/**
 * Interactive Java console interface for operating ParcelX directly from a terminal.
 * Shares the exact same {@link ParcelManager} and SQLite repository as the HTTP server.
 */
public class ConsoleCliRunner {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final ParcelManager parcelManager;

    public ConsoleCliRunner(ParcelManager parcelManager) {
        if (parcelManager == null) {
            throw new IllegalArgumentException("ParcelManager must not be null.");
        }
        this.parcelManager = parcelManager;
    }

    public void run() {
        Scanner scanner = new Scanner(System.in);
        boolean running = true;

        System.out.println("\n=== ParcelX — Campus Mailroom Console ===");
        while (running) {
            printMenu();
            System.out.print("Select option (1-8): ");
            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    handleRegister(scanner);
                    break;
                case "2":
                    handleTrack(scanner);
                    break;
                case "3":
                    handleStatusUpdate(scanner);
                    break;
                case "4":
                    handleListAll();
                    break;
                case "5":
                    handlePendingList();
                    break;
                case "6":
                    handleDashboardSummary();
                    break;
                case "7":
                    int seeded = parcelManager.seedDemoData();
                    System.out.println("Sample data loaded (" + seeded + " new records).");
                    break;
                case "8":
                    running = false;
                    System.out.println("Exiting ParcelX Console.");
                    break;
                default:
                    System.out.println("Invalid selection. Enter a number from 1 to 8.");
            }
        }
    }

    private void printMenu() {
        System.out.println("\n----------------------------------------");
        System.out.println("1. Register New Parcel");
        System.out.println("2. Search / Track Parcel by ID");
        System.out.println("3. Update Parcel Status");
        System.out.println("4. View All Registered Parcels");
        System.out.println("5. View Pending Deliveries");
        System.out.println("6. View Dashboard Summary Counts");
        System.out.println("7. Load Sample Campus Parcels");
        System.out.println("8. Exit");
        System.out.println("----------------------------------------");
    }

    private void handleRegister(Scanner scanner) {
        System.out.print("Sender name: ");
        String sender = scanner.nextLine();
        System.out.print("Recipient name: ");
        String recipient = scanner.nextLine();
        System.out.print("Department / Hostel (optional): ");
        String department = scanner.nextLine();
        System.out.print("Parcel description (optional): ");
        String description = scanner.nextLine();

        try {
            ParcelDetails created = parcelManager.registerParcel(sender, recipient, department, description);
            Parcel p = created.getParcel();
            System.out.println("\n[REGISTERED] Tracking ID: " + p.getTrackingId());
            System.out.println("Status: " + p.getStatus().getDisplayName()
                    + " | Time: " + p.getCreatedAt().format(TS_FMT));
        } catch (InvalidInputException e) {
            System.out.println("[ERROR] " + e.getMessage());
        }
    }

    private void handleTrack(Scanner scanner) {
        System.out.print("Enter Tracking ID: ");
        String trackingId = scanner.nextLine();
        try {
            ParcelDetails details = parcelManager.getParcelDetails(trackingId);
            Parcel p = details.getParcel();
            System.out.println("\nTracking ID : " + p.getTrackingId());
            System.out.println("Sender      : " + p.getSender());
            System.out.println("Recipient   : " + p.getRecipient());
            System.out.println("Department  : " + (p.getDepartment().isEmpty() ? "-" : p.getDepartment()));
            System.out.println("Description : " + (p.getDescription().isEmpty() ? "-" : p.getDescription()));
            System.out.println("Status      : " + p.getStatus().getDisplayName());
            System.out.println("Registered  : " + p.getCreatedAt().format(TS_FMT));
            System.out.println("History:");
            for (TrackingEvent ev : details.getHistory()) {
                String from = ev.getPreviousStatus() == null ? "NEW" : ev.getPreviousStatus().getDisplayName();
                System.out.println("  - [" + ev.getEventTimestamp().format(TS_FMT) + "] "
                        + from + " -> " + ev.getNewStatus().getDisplayName()
                        + " (" + ev.getRemarks() + ")");
            }
        } catch (InvalidInputException | ParcelNotFoundException e) {
            System.out.println("[NOT FOUND / ERROR] " + e.getMessage());
        }
    }

    private void handleStatusUpdate(Scanner scanner) {
        System.out.print("Enter Tracking ID: ");
        String trackingId = scanner.nextLine();
        System.out.print("New Status (Out for Delivery / Delivered / Returned): ");
        String newStatus = scanner.nextLine();
        System.out.print("Remarks (optional): ");
        String remarks = scanner.nextLine();

        try {
            ParcelDetails updated = parcelManager.updateParcelStatus(trackingId, newStatus, remarks);
            System.out.println("[UPDATED] " + updated.getParcel().getTrackingId()
                    + " is now " + updated.getParcel().getStatus().getDisplayName());
        } catch (InvalidInputException | ParcelNotFoundException | InvalidStatusTransitionException e) {
            System.out.println("[ERROR] " + e.getMessage());
        }
    }

    private void handleListAll() {
        List<Parcel> parcels = parcelManager.getAllParcels("", "");
        printParcelTable("All Registered Parcels", parcels);
    }

    private void handlePendingList() {
        List<Parcel> pending = parcelManager.getPendingDeliveries();
        printParcelTable("Pending Deliveries (Received / Out for Delivery)", pending);
    }

    private void handleDashboardSummary() {
        DashboardSummary summary = parcelManager.getDashboardSummary();
        System.out.println("\n--- Dashboard Summary ---");
        System.out.println("Total Parcels    : " + summary.getTotalParcels());
        System.out.println("Received         : " + summary.getReceivedCount());
        System.out.println("Out for Delivery : " + summary.getOutForDeliveryCount());
        System.out.println("Delivered        : " + summary.getDeliveredCount());
        System.out.println("Returned         : " + summary.getReturnedCount());
        System.out.println("Pending Total    : " + summary.getPendingCount());
    }

    private void printParcelTable(String title, List<Parcel> parcels) {
        System.out.println("\n--- " + title + " (" + parcels.size() + ") ---");
        if (parcels.isEmpty()) {
            System.out.println("(No records found)");
            return;
        }
        for (Parcel p : parcels) {
            System.out.printf("%-18s | %-18s | %-18s | %-16s | %s%n",
                    p.getTrackingId(),
                    truncate(p.getSender(), 18),
                    truncate(p.getRecipient(), 18),
                    p.getStatus().getDisplayName(),
                    p.getCreatedAt().format(TS_FMT));
        }
    }

    private String truncate(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max - 3) + "...";
    }
}
