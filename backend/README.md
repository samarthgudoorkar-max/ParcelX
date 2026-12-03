# ParcelX Backend (Java + SQLite JDBC)

The ParcelX backend owns **100% of business logic**, parcel lifecycle rules, unique tracking ID generation, input validation, SQLite persistence, and the built-in REST + static file HTTP server.

## Requirements

- **Java**: JDK 17 or newer (tested on JDK 26.0.2)
- **Libraries** (placed in `backend/lib/`):
  - `sqlite-jdbc-3.47.2.0.jar` (SQLite JDBC driver)
  - `slf4j-api-2.0.16.jar` & `slf4j-nop-2.0.16.jar` (required by `sqlite-jdbc`)
  - `json-20240303.jar` (`org.json` lightweight JSON codec)

## Compile & Run

From `ParcelX/backend/`:

```bash
mkdir -p out
javac -cp "lib/*" -d out $(find src/main/java -name "*.java")
java -cp "out:lib/*" com.parcelx.Main
```

Optional CLI flags:
- `--port=8080` — HTTP server port (defaults to `8080` or `PORT` env var)
- `--db=data/parcelx.db` — SQLite file path (defaults to `data/parcelx.db`)
- `--no-seed` — Skips automatic idempotent seeding of the 20 predefined tracking IDs (`26951A0001`–`26951A0020`)
- `--cli` — Launches the interactive Java console menu instead of the HTTP server

## Run Automated Tests

```bash
mkdir -p out
javac -cp "lib/*" -d out $(find src/main/java tests -name "*.java")
java -cp "out:lib/*" com.parcelx.ParcelXTestSuite
```
