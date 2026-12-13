# Smart City EV Charging Station Locator & Booking System (JavaFX + JDBC + MySQL)

Layered architecture: `model` / `exception` / `util` / `dao` / `ui` (JavaFX). The `resources/style.css` file themes the UI.

## Install
* JDK 17+ (21 recommended) - `javac -version`
* MySQL Server 8+ (your folder may be named differently, e.g. `MySQL Server 26.10`)
* **JavaFX SDK** (same or newer major version family as your JDK; 21 LTS works with JDK 21+) - https://gluonhq.com/products/javafx/ -> extract, e.g. `C:\javafx-sdk-21.0.5`
* **MySQL Connector/J** jar -> put it in `lib\`

## Set up the database (once)
```
cmd /c '"C:\Program Files\MySQL\MySQL Server <your version>\bin\mysql.exe" -u root -p < schema.sql'
```

## Run (Windows PowerShell, from the project folder)
Easiest - the script compiles and runs:
```
powershell -ExecutionPolicy Bypass -File .\run.ps1 -JavaFx "C:\javafx-sdk-21.0.5" -DbPassword "YOURPASSWORD"
```
Manual:
```
mkdir out
javac --module-path "C:\javafx-sdk-21.0.5\lib" --add-modules javafx.controls -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java --module-path "C:\javafx-sdk-21.0.5\lib" --add-modules javafx.controls -cp "out;lib\*" "-Ddb.user=root" "-Ddb.password=YOURPASSWORD" ui.App
```
Always run from the project folder so `resources\style.css` is found.

## Demo logins
Admin: `admin` / `admin123` (choose **Admin**) - Users: `rahul` / `user123`, `priya` / `user123`.

## Rubric map
| Rubric item | Where |
|---|---|
| OOP | abstract `ChargingPoint` -> `ACStandardCharger`/`DCFastCharger` (inheritance, polymorphism, overriding); interfaces `Bookable`/`Billable`; **overloading** `calculateChargingCost(kwh)`, `(kwh, boolean)`, `(kwh, LocalDateTime)` and `DistanceUtil.sortByNearest(...)` (coords or landmark name); `static`/`final` constants and session counters; encapsulation; factory `ChargingPoint.create` |
| GUI (JavaFX) | `ui/*View.java`, CSS theme, TableViews with colour-coded status, stat cards, bar chart, live tariff preview, inline-validated dialogs |
| JDBC | `dao/*`: `PreparedStatement`, try-with-resources, FK relations, CRUD, `setAutoCommit(false)`/`commit`/`rollback`, `SELECT ... FOR UPDATE`, overlap check `start_time < new_end AND end_time > new_start` |
| Advanced Java | Streams/lambdas (filter, sort, group), **multithreading** (`Async` runs JavaFX `Task`s on a daemon thread pool so the UI never freezes), File I/O (`BufferedWriter` receipts), generics, functional interface `Async.Work` |
| Exceptions | 4 custom checked exceptions, `try/catch/finally` (transaction cleanup in `BookingDAO`), precise rethrow, user-facing dialogs for every failure |

## Troubleshooting
* `Error: JavaFX runtime components are missing` -> add `--module-path ... --add-modules javafx.controls`.
* `MySQL Connector/J not found` -> jar missing from `lib\`.
* `Access denied` -> wrong `-Ddb.user` / `-Ddb.password`.
* `Unknown database 'ev_charging'` -> run the schema step.
* Page looks unstyled -> run from the project folder (needs `resources\style.css`).

## Web application (additive)

The JavaFX/Swing application above remains available. The web application is an additional React frontend and Spring Boot REST API; it uses the existing `ev_charging` database and the booking price/charge duration models under `src/model`. Do not rerun `schema.sql` against a database containing data: that script drops and recreates the database. The current web API does not require schema changes.

Requirements: JDK 21, Maven 3.9+, Node.js 20.19+ and npm, and MySQL 8+.

1. Create or use the database with the existing `schema.sql` only for a fresh install. For existing data, keep the current database as-is.
2. Copy `backend/.env.example` to `backend/.env`. Set `DB_URL`, `DB_USER`, and `DB_PASSWORD` for your MySQL server. Set `JWT_SECRET` to a private random string of at least 32 characters. Never commit actual credentials. Spring Boot imports this `.env` file when started from `backend/`.
3. In PowerShell, change to `backend/` and run `.\run.ps1`. The launcher checks the required settings and uses installed Maven or the project-local portable Maven at `backend/.tools/`. Alternatively, with Maven installed globally, run `mvn spring-boot:run`. The API listens on `http://localhost:8080`; `/api/health` is a health check.
4. In another terminal, in `frontend/`, run `npm install` and then `npm run dev`. Open `http://localhost:5173`. Set `VITE_API_URL` if the API uses another host or port.

The API exposes public registration/login and station discovery, authenticated booking create/list/cancel operations, and role-protected admin overview, booking/user listing, station CRUD, and port CRUD/status endpoints. The browser includes a role-aware admin overview and data tables, plus station creation/deletion; port edit/status controls and booking status management are available through the protected API. The first successful web login upgrades an existing 64-character legacy SHA-256 password digest to BCrypt, preserving the user's password and account. New web registrations use BCrypt. Login issues a 12-hour bearer token. Use HTTPS and a secret manager for deployed environments; the sample configuration is for local development.

Current database records include only users, stations, ports, and bookings. The web UI therefore does not claim real vehicle battery state, charging telemetry, subscriptions, completed road-trip GPS, or hardware sessions. Interactive station maps use OpenStreetMap tiles and real station coordinates. The desktop receipt export and desktop admin screens remain preserved. Web receipt export, profile and vehicle editing, booking-derived analytics charts, trip routing/history beyond reservations, and remaining admin edit/status controls are follow-on work because those operations/data are not yet represented in the browser interface.
