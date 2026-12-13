<div align="center">

<h1>✈ AeroNexus</h1>

<p><strong>Airline reservations &amp; flight operations</strong></p>

<p>Book a round trip, retry a declined payment and check in with one booking reference.</p>

<h3><a href="https://aeronexusairlinereservationsystem-production.up.railway.app/">Open Live Demo ↗</a></h3>

<p>
  <a href="https://aeronexusairlinereservationsystem-production.up.railway.app/api/v1/system/status">API status</a> &nbsp; · &nbsp;
  <a href="#quick-start">Quick start</a> &nbsp; · &nbsp;
  <a href="docs/Architecture.md">Architecture</a> &nbsp; · &nbsp;
  <a href="docs/API.md">API reference</a>
</p>

<code>Java 21</code> &nbsp; <code>Spring Boot 3.5</code> &nbsp; <code>React 19</code> &nbsp; <code>TypeScript</code> &nbsp; <code>PostgreSQL</code>

</div>

---

## Who gets seat 5A?

Two passengers see **5A** on the same seat map. When they both click **Hold seats**, the server checks availability again inside a database transaction. One passenger gets a booking reference (PNR). The other gets an HTTP 409 conflict and can choose another seat.

The [`atomicRace` test](backend/src/test/java/com/aeronexus/ReservationTest.java#L70) starts 100 Java virtual threads together. Each tries to hold 5A using the same account and a different request key. The test expects the following result.

| Competing requests | Successful holds | Seat conflicts | Duplicate allocations |
| :---: | :---: | :---: | :---: |
| **100** | **1** | **99** | **0** |

To reproduce the race on Windows with JDK 21, run this from the repository root.

```powershell
Set-Location backend
.\mvnw.cmd "-Dtest=ReservationTest#atomicRace" test
Set-Location ..
```

## Try a booking

| Departure | Arrival | Sample flight | Duration | Cabin |
| --- | --- | --- | --- | --- |
| **DEL** · New Delhi | **BOM** · Mumbai | AN328 | 2h 10m | Economy |

1. **[Find a flight](https://aeronexusairlinereservationsystem-production.up.railway.app/)** for tomorrow. Choose a departure and create an account using fictional details and a unique demo password.
2. **Pick a seat.** Try 5A if available, add 5 kg of baggage and apply `FLY10`. Review the fare and hold the seat.
3. **Simulate a decline.** Retry before the timer expires. Compare the PNR before and after payment. It stays the same.
4. **Check in.** Open **My trips** and check in for an eligible flight. Print the boarding pass or save it as a PDF.
5. **Try cancellation on a second booking** before the cutoff. The seat returns to inventory while the trip history retains the simulated refund.

> **Demo only.** The schedule is fictional. No real payments are collected and the QR passes are not valid for travel.

## Inside the reservation engine

**How can a passenger take ten minutes to pay without blocking everyone else?** The server locks the flight row only while it checks the fare and writes the reservation. After commit, a seat allocation keeps the seat reserved. The hold expires after ten minutes or 30 minutes before departure, whichever comes first.

```mermaid
stateDiagram-v2
    [*] --> Held: All seats reserved
    Held --> Held: Payment declined
    Held --> Confirmed: Payment approved
    Held --> Expired: Deadline reached
    Held --> Cancelled: Hold released
    Confirmed --> Cancelled: Full refund
    Expired --> [*]
    Cancelled --> [*]
```

| What can go wrong? | How the system responds |
| --- | --- |
| Two people claim the same seat | A flight row lock serializes the checks. A primary key on `(flight, seat)` prevents duplicate allocations. |
| A return seat disappears during checkout | One transaction covers every passenger and both legs. The failed request leaves no partial outbound reservation. |
| The browser loses a successful response | A retry with the same account, request key and payload returns the original PNR. Changing the payload produces a conflict. |
| A customer abandons checkout | Availability excludes expired holds. A new request can reclaim a seat before the scheduled cleanup runs. |
| Demand changes after a search | The server recalculates the price with `BigDecimal` and rejects a stale total. |

**Why lock the flight?** A single lock makes occupancy-based pricing and group bookings easier to keep consistent. The trade-off is that two customers choosing different seats on the same departure can still wait for each other.

[Read the transaction code](backend/src/main/java/com/aeronexus/Reservations.java) · [Inspect the SQL constraints](backend/src/main/resources/db/migration/V1__reservations.sql)

## Passenger and operator features

| Passenger portal | Operations console |
| --- | --- |
| Search 56 directed routes across 8 airports in local time | Schedule flights with a gate, departure time, duration and fare |
| Reserve one-way or return trips for up to 4 passengers | Delay departures and update affected trip histories |
| Choose from 48 seats and add baggage per traveller | Cancel a flight and refund affected active itineraries |
| Retrieve tickets by PNR and check in per flight | Track confirmed sales, active holds, refunds and seats sold by route |

<details>
<summary><strong>Fare example and booking rules</strong></summary>

A ₹3,110 economy fare plus 5 kg of baggage at ₹110/kg gives a subtotal of ₹3,660. Applying `FLY10` saves ₹366, bringing the total to **₹3,294**.

- **Business class** adds ₹3,200 per seat in rows 1–2. Economy occupies rows 3–8.
- **Baggage** includes 15 kg per passenger. Extra 5 kg and 10 kg options are priced per flight.
- **Demand pricing** increases the original base fare by 10% at 24 allocated seats and by 25% at 36. The coupon discount is capped at ₹1,500.
- **Check-in** opens 48 hours before each departure and closes 30 minutes before it. The return leg can remain an e-ticket while the outbound leg has a boarding pass.
- **Cancellation** closes 30 minutes before the first departure. The demo refunds the entire confirmed itinerary.

</details>

## Architecture

Spring Boot serves the compiled React interface and the REST API from one application. Flyway manages a shared schema for the local H2 database and PostgreSQL.

| Layer | Implementation | Source |
| --- | --- | --- |
| Web client | React, TypeScript, Vite | [Seat map and tickets](frontend/src/FlightViews.tsx) |
| HTTP API | Java 21, Spring Web MVC | [Booking endpoints](backend/src/main/java/com/aeronexus/BookingApi.java) |
| Identity | BCrypt, server-side sessions, customer and admin roles | [Accounts](backend/src/main/java/com/aeronexus/Accounts.java) |
| Inventory | Spring JDBC, row locks, time-zone conversion | [Flights](backend/src/main/java/com/aeronexus/Flights.java) |
| Delivery | Multi-stage Docker build, Railway hosting | [Dockerfile](Dockerfile) |

## Quick start

With Git and Docker installed, run the following from a terminal.

```sh
git clone https://github.com/Aman4138/AeroNexusAirlineReservationSystem.git
cd AeroNexusAirlineReservationSystem
docker build -t aeronexus .
docker run --rm --name aeronexus -p 127.0.0.1:8080:8080 -v aeronexus-data:/app/data aeronexus
```

Open [the local app](http://127.0.0.1:8080) after startup. The named volume preserves the H2 database between runs. Stop with Ctrl+C.

Check [API status](http://127.0.0.1:8080/api/v1/system/status) or [list airports](http://127.0.0.1:8080/api/v1/airports) in your browser. The [PowerShell walkthrough](docs/API.md#powershell-demonstration) creates a test account, finds a free seat and confirms a booking using the REST API.

<details>
<summary><strong>Run from source without Docker</strong></summary>

Install JDK 21 and Node.js 22 or 24 with npm. The Maven Wrapper is included. A fresh clone needs a build because Git excludes the generated JAR and frontend bundle.

**Windows PowerShell**

```powershell
.\scripts\build.ps1
.\Start-AeroNexus.cmd
```

**Linux or macOS**

```sh
sh scripts/build.sh
java -Xmx384m -jar AeroNexus.jar
```

If your distribution already contains `AeroNexus.jar`, skip the build and use the launcher or Java command.

For a local operator demo, sign in as `ops@aeronexus.test` with the password generated in the local console. Set `AERO_ADMIN_PASSWORD` privately to supply your own password. Keep credentials and terminal logs out of version control.

</details>

<details>
<summary><strong>Connect PostgreSQL 16</strong></summary>

Build the JAR, stop the application and run these commands from the project root in PowerShell with Docker Compose available.

```powershell
$env:DB_PASSWORD = Read-Host 'Local PostgreSQL password'
docker compose up -d --wait db
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/aeronexus'
$env:DB_USER = 'aero'
java -Xmx384m -jar AeroNexus.jar
```

Use the same password when reconnecting to the existing volume. Stop the app and run `docker compose stop db` when finished. Switching databases does not transfer H2 bookings into PostgreSQL.

</details>

## Verification

The [Java suite](backend/src/test/java/com/aeronexus/ReservationTest.java) contains **12 tests**. It covers concurrency, authorization, expiry, fare validation, payment retries and refunds.

| Test | Expected outcome |
| --- | --- |
| `atomicRace` | Exactly one competing request holds 5A |
| `atomicRoundTrip` | A return-seat conflict leaves the outbound seat free |
| `replayAndCancellation` | Repeated actions produce only one capture and one refund |
| `thresholdRaisesFareAndOldPriceIsRejected` | A stale quote cannot bypass a fare increase |

From the `backend` directory, run `.\mvnw.cmd test` on Windows or `sh ./mvnw test` on Linux and macOS. The default test database is isolated H2. To test against PostgreSQL, set `TEST_DATABASE` (JDBC URL), `TEST_USER` and `TEST_PASSWORD` for a fresh disposable database before running the suite.

[Browser test guide](docs/Verification.md) · [API examples](docs/API.md) · [Architecture decisions](docs/Architecture.md)

---

<div align="center">
  <strong><a href="https://aeronexusairlinereservationsystem-production.up.railway.app/">Launch AeroNexus ↗</a></strong> &nbsp; · &nbsp; <a href="https://github.com/Aman4138">Aman4138 on GitHub</a>
</div>
