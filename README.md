# ParcelX — Smart Campus Parcel Management System

**AAT-II Object Oriented Programming (ACSE01) Hackathon**  
**Problem Statement:** PS 01 — Campus Parcel Tracker  
**Theme:** Logistics and Smart Transport

---

## 1. Problem Overview

A campus mailroom receives parcels daily for students, faculty, and academic departments. Manual logbooks or ad-hoc spreadsheets make it difficult to:
- Assign unique, traceable tracking numbers upon parcel arrival.
- Enforce consistent delivery lifecycle states (`Received`, `Out for Delivery`, `Delivered`, `Returned`).
- Audit when and why a parcel changed status.
- Separate active deliveries awaiting dispatch from completed or returned packages.
- Persist records reliably across restarts.

## 2. Proposed Solution

**ParcelX** is a **Java-first** campus mailroom operations system built around a clean Object-Oriented domain core, Java's built-in `HttpServer`, SQLite persistence via JDBC, and an executive dark-mode web dashboard (**Obsidian & Bullion**).

All business logic, validation, tracking ID generation, lifecycle transitions, pending-delivery calculations, CSV export, and database queries live in Java. The frontend (HTML, CSS, and lightweight TypeScript) serves strictly as a presentation and HTTP client layer.

---

## 3. Technology Stack & Language Distribution

| Layer | Technology | Responsibility |
| --- | --- | --- |
| Core Backend & Business Logic | **Java (JDK 17+, verified on JDK 26.0.2)** | Domain models, validation, ID generation, transition rules, REST API, CLI |
| HTTP Server | **Java Built-in `com.sun.net.httpserver.HttpServer`** | Serves REST API (`/api/*`) and static frontend assets (`/`) |
| Persistence | **SQLite + JDBC (`sqlite-jdbc-3.47.2.0.jar`)** | Transactional storage via `PreparedStatement` and `try-with-resources` |
| JSON Codec | **`org.json` (`json-20240303.jar`)** | Minimal, zero-transitive-dependency JSON parsing and serialization |
| Frontend Structure & Style | **Semantic HTML5 + CSS3** | Obsidian & Bullion command-center UI |
| Frontend Interaction | **TypeScript (compiled to ES2020 JS)** | DOM events, `fetch` API calls, rendering server responses |

### Measured Source-Code Breakdown

- **Excluding generated `frontend/js/app.js` (GitHub Linguist aligned via `.gitattributes`):**
  - **Java:** 2,822 lines (**67.1%**) / 114,757 bytes (**64.1%**)
  - **TypeScript:** 565 lines (13.4%)
  - **HTML:** 491 lines (11.7%)
  - **CSS:** 330 lines (7.8%)
- **Including compiled `frontend/js/app.js`:**
  - **Java:** 2,822 lines (**60.3%**) / 114,757 bytes (**57.3%**)

---

## 4. Architecture Diagram

```text
+-------------------------------------------------------------------+
|                   Frontend (Browser — Same Origin)                |
|   index.html  +  css/styles.css  +  ts/app.ts (compiled js/app.js)|
+---------------------------------+---------------------------------+
                                  | HTTP / JSON (fetch)
                                  v
+-------------------------------------------------------------------+
|                 Java Built-in HttpServer (Port 8080)              |
|   StaticFileHandler (/)         ParcelHttpHandler (/api/*)        |
|                                 ConsoleCliRunner (--cli mode)     |
+---------------------------------+---------------------------------+
                                  |
                                  v
+-------------------------------------------------------------------+
|                  Service & Domain Layer (Java OOP)                |
|   ParcelManager  |  ValidationUtil  |  TrackingIdGenerator        |
|   Parcel  |  ParcelStatus (Enum)  |  TrackingEvent  |  Summary    |
+---------------------------------+---------------------------------+
                                  |
                                  v
+-------------------------------------------------------------------+
|               Persistence Layer (JDBC + SQLite)                   |
|   ParcelRepository (Interface) -> SqliteParcelRepository          |
|   DatabaseManager -> data/parcelx.db (parcels + tracking_history) |
+-------------------------------------------------------------------+
```

---

## 5. Class Descriptions

| Package | Class / Interface | Responsibility |
| --- | --- | --- |
| `com.parcelx` | `Main` | Parses CLI flags (`--port`, `--db`, `--seed`, `--cli`), initializes schema, and starts either the HTTP server or console menu. |
| `com.parcelx.model` | `Parcel` | Core encapsulated entity with `trackingId`, `sender`, `recipient`, `department`, `description`, `status`, `createdAt`, `updatedAt`, and controlled `transitionStatus()`. |
| `com.parcelx.model` | `ParcelStatus` | Enum for the four official statuses (`Received`, `Out for Delivery`, `Delivered`, `Returned`) with `isPending()`, `isTerminal()`, and `canTransitionTo()`. |
| `com.parcelx.model` | `TrackingEvent` | Immutable audit event representing a single status transition in a parcel's timeline. |
| `com.parcelx.model` | `ParcelDetails` | Aggregate wrapper pairing a `Parcel` with its unmodifiable chronological `List<TrackingEvent>`. |
| `com.parcelx.model` | `DashboardSummary` | Encapsulates live counts (`total`, `received`, `outForDelivery`, `delivered`, `returned`, `pending`) computed from SQLite. |
| `com.parcelx.service` | `ParcelManager` | Coordinates registration, tracking lookups, status updates, pending-delivery filtering, CSV export, and idempotent demo seeding. |
| `com.parcelx.repository` | `ParcelRepository` | Persistence interface decoupling business services from JDBC details. |
| `com.parcelx.repository` | `SqliteParcelRepository` | SQLite JDBC repository using `PreparedStatement`, atomic transactions, and `try-with-resources`. |
| `com.parcelx.database` | `DatabaseManager` | Opens JDBC connections with `PRAGMA foreign_keys = ON` and initializes tables/indexes automatically. |
| `com.parcelx.controller` | `ParcelHttpHandler` | Maps REST endpoints (`/api/dashboard`, `/api/parcels`, `/api/parcels/{id}`, `/api/parcels/{id}/status`, `/api/parcels/pending`, `/api/parcels/export`, `/api/demo/seed`) to `ParcelManager`. |
| `com.parcelx.controller` | `StaticFileHandler` | Safely serves `frontend/` static files with path-traversal protection. |
| `com.parcelx.controller` | `ParcelXServer` | Configures and manages the `HttpServer` and executor lifecycle. |
| `com.parcelx.controller` | `ConsoleCliRunner` | Optional interactive Java console interface (`--cli`) sharing the same `ParcelManager` and database. |
| `com.parcelx.util` | `ValidationUtil` | Validates and sanitizes sender, recipient, department, description, remarks, and tracking IDs. |
| `com.parcelx.util` | `TrackingIdGenerator` | Generates unique tracking IDs in `PX-YYYYMMDD-XXXX` format using `SecureRandom` and repository collision checks. |
| `com.parcelx.util` | `JsonMapper` | Serializes and parses JSON payloads using `org.json`. |
| `com.parcelx.exception` | `InvalidInputException`, `ParcelNotFoundException`, `InvalidStatusTransitionException`, `DataAccessException` | Domain-specific runtime exceptions mapped cleanly to HTTP `400`, `404`, `409`, and `500`. |

---

## 6. OOP Concepts Demonstrated

- **Encapsulation:** Private fields with immutable or controlled update methods (e.g., `Parcel.transitionStatus()` instead of raw `setStatus()`).
- **Abstraction & Interfaces:** `ParcelRepository` defines persistence operations independently of `SqliteParcelRepository`.
- **Enums with Behavior:** `ParcelStatus` encapsulates display names, pending/terminal flags, and valid transition rules.
- **Constructors & Overloading:** Distinct constructors in `Parcel` and `TrackingEvent` for fresh creation vs. database reconstruction.
- **Collections (`ArrayList`, `List`, `EnumSet`, `Map`):** Used across repository queries, pending filtering, MIME mappings, and query-parameter parsing.
- **Exception Handling:** Custom exception hierarchy separating validation errors, missing records, invalid state transitions, and SQL failures.

---

## 7. Database Schema (`backend/data/parcelx.db`)

### Table 1: `parcels`
| Column | Type & Constraints | Purpose |
| --- | --- | --- |
| `tracking_id` | `TEXT PRIMARY KEY` | Unique Java-generated parcel identifier |
| `sender` | `TEXT NOT NULL` | Sender / courier name |
| `recipient` | `TEXT NOT NULL` | Campus recipient name |
| `department` | `TEXT NOT NULL DEFAULT ''` | Optional hostel, wing, or department |
| `description` | `TEXT NOT NULL DEFAULT ''` | Optional package contents/notes |
| `status` | `TEXT NOT NULL CHECK (...)` | One of `Received`, `Out for Delivery`, `Delivered`, `Returned` |
| `created_at` | `TEXT NOT NULL` | ISO-8601 registration timestamp |
| `updated_at` | `TEXT NOT NULL` | ISO-8601 last update timestamp |

### Table 2: `tracking_history`
| Column | Type & Constraints | Purpose |
| --- | --- | --- |
| `event_id` | `INTEGER PRIMARY KEY AUTOINCREMENT` | Chronological event sequence ID |
| `tracking_id` | `TEXT NOT NULL REFERENCES parcels(tracking_id) ON DELETE CASCADE` | Associated parcel |
| `previous_status` | `TEXT` | Prior status (`NULL` on initial registration) |
| `new_status` | `TEXT NOT NULL CHECK (...)` | Resulting status |
| `event_timestamp` | `TEXT NOT NULL` | ISO-8601 event timestamp |
| `remarks` | `TEXT NOT NULL DEFAULT ''` | Operator notes or auto-generated transition note |

---

## 8. Main Features & API Endpoints

- **GET `/api/dashboard`** — Real-time SQLite summary counts (`total`, `received`, `outForDelivery`, `delivered`, `returned`, `pending`) + recent activity.
- **POST `/api/parcels`** — Validates input, generates unique `PX-YYYYMMDD-XXXX` ID, stores parcel in `Received` state + initial history event.
- **GET `/api/parcels/{trackingId}`** — Fetches parcel record and full chronological tracking timeline.
- **PUT `/api/parcels/{trackingId}/status`** — Validates and applies status transition, records audit event in `tracking_history`.
- **GET `/api/parcels/pending`** — Returns all parcels in `Received` or `Out for Delivery` state (excluding `Delivered` and `Returned`).
- **GET `/api/parcels`** — Lists all registered parcels with optional `?status=...` and `?q=...` filters.
- **GET `/api/parcels/export`** — Exports all parcel records as an RFC-4180 CSV file.
- **POST `/api/demo/seed`** — Idempotently loads all 20 exact predefined campus parcels (`26951A0001`–`26951A0020`) without duplicating existing rows.

### Web Routes & Theme Support

- **`/` & `/track`** — Student-facing ParcelX opening page and live parcel tracking portal (`frontend/index.html`).
- **`/admin`** — Mailroom Operations Admin Dashboard (`frontend/admin.html`).
- **Light / Dark Mode** — Default Obsidian & Bullion dark mode with a persistent, accessible Light/Dark toggle stored in `localStorage` across both `/` and `/admin`.

---

## 9. Validation & Lifecycle Rules

- **Sender & Recipient:** Required, trimmed, control characters stripped, length `2–100` characters.
- **Department / Description / Remarks:** Optional, trimmed, max `80` / `300` / `200` characters respectively.
- **Tracking ID:** Normalized uppercase, matches `^[A-Z0-9-]{4,32}$`.
- **Allowed Status Transitions:**
  - `Received` &rarr; `Out for Delivery` or `Returned`
  - `Out for Delivery` &rarr; `Delivered` or `Returned`
  - `Delivered` &rarr; *Terminal state (no further transitions)*
  - `Returned` &rarr; *Terminal state (no further transitions)*
  - Duplicate transitions (e.g. `Received` &rarr; `Received`) are rejected with HTTP `409 Conflict`.

---

## 10. Assumptions

1. A single campus mailroom hub manages all incoming parcels locally.
2. `Delivered` and `Returned` are terminal states; once completed, parcels cannot be re-opened.
3. Tracking IDs use `PX-YYYYMMDD-XXXX` format with an unambiguous alphanumeric suffix checked against SQLite for uniqueness.
4. No external cloud database or authentication server is required for the local mailroom demo.

---

## 11. How to Run the Application

### Prerequisites
- **JDK 17 or newer** (verified on **Java 26.0.2**)
- **SQLite JDBC & `org.json` JARs** in `ParcelX/backend/lib/`:
  - `sqlite-jdbc-3.47.2.0.jar`
  - `slf4j-api-2.0.16.jar`
  - `slf4j-nop-2.0.16.jar`
  - `json-20240303.jar`

If `backend/lib/` is empty on a fresh clone, download the 4 minimal JARs from Maven Central:
```bash
mkdir -p ParcelX/backend/lib
curl -sL -o ParcelX/backend/lib/sqlite-jdbc-3.47.2.0.jar https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.47.2.0/sqlite-jdbc-3.47.2.0.jar
curl -sL -o ParcelX/backend/lib/slf4j-api-2.0.16.jar https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar
curl -sL -o ParcelX/backend/lib/slf4j-nop-2.0.16.jar https://repo1.maven.org/maven2/org/slf4j/slf4j-nop/2.0.16/slf4j-nop-2.0.16.jar
curl -sL -o ParcelX/backend/lib/json-20240303.jar https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar
```

### Option A: Quick Start (Recommended)
From `ParcelX/`:
```bash
./run.sh
```
*(On startup, Java automatically ensures all 20 exact predefined tracking IDs `26951A0001`–`26951A0020` exist idempotently without duplicating records or touching user-created parcels. Pass `--no-seed` to skip auto-seeding.)*

### Option B: Manual Compile & Run
From `ParcelX/backend/`:
```bash
mkdir -p out
find src/main/java -name "*.java" -print0 | xargs -0 javac -cp "lib/*" -d out
java --enable-native-access=ALL-UNNAMED -cp "out:lib/*" com.parcelx.Main --port=8080
```
*(Omit `--enable-native-access=ALL-UNNAMED` on JDK 17–21.)*

### Accessing the Application
- **Student Tracking Portal:** Open `http://localhost:8080/` (or `http://localhost:8080/track`) in your browser.
- **Mailroom Admin Dashboard:** Open `http://localhost:8080/admin` (or click **Mailroom Admin** in the top navigation).
- **SQLite Database File:** `ParcelX/backend/data/parcelx.db` (created automatically on startup).
- **Interactive Console Mode:** Run `./run.sh --cli` to use the Java terminal menu.

### Recompiling TypeScript (Optional — `frontend/js/app.js` is already compiled)
From `ParcelX/frontend/`:
```bash
npx -p typescript tsc -p tsconfig.json
```

### Troubleshooting
- **Port 8080 already in use:** Run `./run.sh --port=8090` and open `http://localhost:8090`.
- **SQLite driver not found:** Ensure all 4 JARs exist inside `ParcelX/backend/lib/`.
- **Native-access warning on JDK 24+:** Use `./run.sh` or pass `--enable-native-access=ALL-UNNAMED`.

---

## 12. Automated Testing & Observed Results

Run the pure-Java automated test suite from `ParcelX/backend/`:
```bash
mkdir -p out
find src/main/java tests -name "*.java" -print0 | xargs -0 javac -cp "lib/*" -d out
java --enable-native-access=ALL-UNNAMED -cp "out:lib/*" com.parcelx.ParcelXTestSuite
```

**Observed Execution Result:** **31 passed, 0 failed** covering:
1. Valid parcel registration and unique tracking ID generation (16 distinct IDs).
2. Rejection of empty/blank sender and recipient fields.
3. Tracking search for existing and nonexistent IDs (`ParcelNotFoundException` / HTTP `404`).
4. Status updates: `Received -> Out for Delivery -> Delivered`, and transitions to `Returned`.
5. Rejection of invalid status strings (`400`), duplicate transitions (`409`), skipped transitions (`Received -> Delivered`), and transitions out of terminal states (`Delivered`, `Returned`).
6. Pending-delivery verification (`Received` & `Out for Delivery` included; `Delivered` & `Returned` excluded).
7. Chronological `tracking_history` recording for every update.
8. Persistence across simulated application restart and live OS-process restart (`data/parcelx.db`).
9. Idempotent seeding of all 20 exact predefined tracking IDs (`26951A0001`–`26951A0020`), legacy seed migration preserving user parcels, and HTTP routing for `/`, `/track`, and `/admin`.

---

## 13. Hackathon Demonstration Checklist

1. Start ParcelX (`./run.sh`) and open `http://localhost:8080`.
2. **Register a parcel** using the Register Parcel view (or Quick Registration).
3. Copy the **Java-generated Tracking ID** from the registration receipt.
4. **Search for that parcel** in Track Parcel and inspect its initial `Received` history event.
5. **Update its status** to `Out for Delivery` (and confirm in the modal), then inspect the updated **tracking timeline**.
6. Open **Pending Deliveries** to confirm active parcels appear while `Delivered`/`Returned` parcels do not.
7. Stop the server (`Ctrl+C`), restart `./run.sh`, and search the same Tracking ID again to demonstrate **SQLite persistence across restarts**.

---

## 14. Team Contributions

| Member Name | Roll Number | Contribution Area |
| --- | --- | --- |
| _[Team Member 1]_ | _[Roll No.]_ | _[Java Domain Models, Validation, OOP Architecture]_ |
| _[Team Member 2]_ | _[Roll No.]_ | _[SQLite Schema, JDBC Repository, Service Layer]_ |
| _[Team Member 3]_ | _[Roll No.]_ | _[Java HttpServer REST API, Automated Testing]_ |
| _[Team Member 4]_ | _[Roll No.]_ | _[Obsidian & Bullion UI, HTML/CSS/TypeScript, Presentation]_ |
