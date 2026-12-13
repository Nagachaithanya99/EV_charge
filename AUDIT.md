# Smart EV Existing Project Audit

Audit date: 2026-12-13

## Existing architecture

The repository is a Java 17+ desktop application. Its layers are `model`, `dao`, `util`, `exception`, and `ui`; the active desktop UI has both JavaFX (`*View`) and Swing (`*Frame`) implementations. JDBC connects directly to MySQL through `DriverManager`. There is no Maven/Gradle build, REST API, browser frontend, automated test suite, or migration framework. `run.ps1` compiles all Java sources and launches JavaFX. `README.md`, `run.ps1`, `schema.sql`, and `resources/style.css` are the project's primary setup/configuration artifacts. A MySQL Connector/J JAR and JavaFX SDK are checked into/local to the project.

## Existing functionality inventory

| Area | Current behavior |
|---|---|
| Accounts | Login checks username, SHA-256 password digest, and selected `USER`/`ADMIN` role. Registration creates only `USER`, requires full name, username `[A-Za-z0-9_.]{3,30}`, password length >=6, and matching confirmation in the UI. |
| Stations | Browse stations alphabetically; zones are listed; available stations are filtered by active station, optional zone, available port and optional connector, then sorted nearest-first using Haversine distance. Built-in location landmarks cover Bengaluru. Admin can add/edit/delete stations. |
| Ports | AC/DC charger polymorphism; connector values are TYPE2, CCS2, CHADEMO; ports can be listed by station, filtered by compatible connector, and managed by admin. Port status is AVAILABLE or MAINTENANCE. Station status is ACTIVE or MAINTENANCE. |
| Booking | Booking validates start/end, future start, minimum 15 minutes, maximum 480 minutes, and estimated charge duration. It checks station/port maintenance and exact connector match, locks the port row, rejects overlapping confirmed intervals (`existing.start < new.end AND existing.end > new.start`), calculates price server side, inserts and commits transactionally. |
| Pricing | AC: base kWh rate, peak multiplier 1.25, 18% GST. DC: base kWh rate, peak multiplier 1.40, INR 15 session fee, 18% GST. Peak window is 18:00 inclusive to 22:00 exclusive. Charge-time formulas account for AC/DC efficiency and DC taper/handshake. |
| Booking lifecycle | Users see their bookings, cancel only their own confirmed booking that has not started, and can export a text receipt for non-cancelled bookings. Reads mark elapsed confirmed bookings completed. Admin sees all bookings and revenue summaries; cancelled bookings are excluded from revenue. |
| Admin | Station and port CRUD/status changes, station/port booking-history deletion constraints through FKs, all-booking view and revenue totals/grouping by station. No user management or analytics beyond booking revenue currently exists. |
| UI | JavaFX and Swing variants provide login/register, user station discovery and booking, booking history/cancel/receipt, admin station/port management and revenue. JavaFX has a theme toggle and async DB work. No subscription, vehicle profile, real charging hardware/session telemetry, trip history, or route planner exists. |

## Database inventory and relationships

`schema.sql` currently drops and recreates `ev_charging` (destructive on rerun), creates four InnoDB tables, and seeds demo users/stations/ports/bookings. `users(id)` is referenced by bookings with default restrictive deletion; `stations(id)` -> `charging_ports(station_id)` cascades; `charging_ports(id)` -> bookings restricts deletion. `bookings` also has a time-order check, unique station/port code, zone index, and port/time index. User secrets are SHA-256 hex in `CHAR(64)`; the seed credentials are documented in README. No password reset, user edit/delete, vehicle table, actual charging session table, or trip table exists.

## Feature-preservation checklist

- [x] Record existing login/registration and role behavior.
- [x] Record location search, connector filter and nearest sorting.
- [x] Record AC/DC tariffs, peak rates, GST, session fee and time estimates.
- [x] Record booking validation and transaction/overlap guarantees.
- [x] Record ownership/time constraints on cancellation and completion housekeeping.
- [x] Record receipt fields/export and admin CRUD/revenue behavior.
- [x] Keep the Java desktop source and existing schema as reference; make web additions additive.
- [x] Expose real station discovery and booking create/list/cancel operations through the web API; the desktop receipt and admin operations remain intact.

## Proposed migration architecture

Keep the current Java source and desktop launch path intact. Add a Spring Boot backend that compiles/reuses the existing model/DAO/util code and places web controllers, authentication, service orchestration, and DTOs in a separate package. Put the React/Vite application in `frontend/`. Keep the current schema compatible; use additive, versioned SQL migrations for any required auth or web additions. Start with real station, port, account, booking and admin endpoints that delegate to existing rules. Browser routes can then consume those APIs. Use BCrypt for newly registered credentials and a compatibility migration path for existing SHA-256 accounts; do not invalidate seeded/existing credentials silently. Never imply real vehicle telemetry, subscriptions, route completion or charging hardware integration without a real data source.

## Planned file changes

Add `backend/pom.xml`, `backend/src/main/java/**` for Spring adapters and services, `backend/src/main/resources/application.yml`, `frontend/package.json`, `frontend/vite.config.js`, `frontend/index.html`, `frontend/src/**`, `database/migrations/**`, and update `README.md` with both desktop and web instructions. Existing `src/**` and `schema.sql` remain in place. Any changes to original DAO/model classes should be narrowly scoped and documented.

## Compatibility issues to handle

1. Existing schema bootstrap destroys data when rerun; migrations must never invoke that drop/recreate script.
2. Existing password hashes are unsalted SHA-256 and cannot be verified as BCrypt. A dual-verification/rehash-on-success pathway is needed to preserve accounts.
3. The Swing and JavaFX UIs coexist and use shared direct JDBC DAOs; the web layer should avoid changing their runtime behavior.
4. Existing SQL enums have no `OFFLINE`, `FAULTY`, live session, user preferences, or vehicle state. Those features need additive schema/API support or must not be represented as live data.
5. Existing nearest search accepts coordinates and connector/zone; browser geolocation is optional and needs a graceful landmark fallback.
6. The three visual reference screenshots were not present in the project files available during this audit, so exact screenshot matching remains subject to those assets.
