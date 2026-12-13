<div align="center">

✈ AeroNexus

Airline reservations & flight operations

Book a round trip, compete for the last seat and check in for your flight.

Open Live Demo ↗

API status   ·   Architecture   ·   API reference   ·   Run locally

Java 21   Spring Boot   React   TypeScript   PostgreSQL

</div>

What happens when two people choose seat 5A at the same time?

Both passengers can see the same seat on their screens. AeroNexus checks availability again inside a database transaction before it promises the seat to either of them. The concurrency test sends 100 competing requests for 5A. One gets the hold. The other 99 receive a conflict.

Take a test flight

From

To

Cabin

Seat

Offer

DEL · New Delhi

BOM · Mumbai

Economy

5A

FLY10

Search flights for tomorrow. Pick a departure and create a demo account using fictional details and a unique password.

Hold a seat. Choose 5A if available, add 5 kg of baggage and apply FLY10. The server reserves your selection for up to ten minutes.

Test a payment failure. Select Simulate decline, then retry before the hold expires. The booking reference (PNR) stays the same.

Check in. Open My trips and check in for an eligible flight. Print the QR boarding pass or save it as a PDF.

This is a simulation. No real flights are booked, no money changes hands and demo passes cannot be used for travel.

Two sides of a booking

Passenger portal

Operations console

Compare non-stop flights across 8 airports and 56 directed routes

Schedule departures with a flight number, local time, fare and gate

Book one-way or return journeys for up to four travellers

Delay a flight by 30 minutes and update affected itineraries

Select seats from a 48-seat cabin and add baggage per person

Cancel a departure and issue full simulated refunds for affected bookings

Find a trip by PNR, airport or passenger name

Review active holds, confirmed sales, refunds and seats sold by route

How seat reservations work

sequenceDiagram
    participant A as Passenger A
    participant S as Booking service
    participant D as Database
    participant B as Passenger B
    A->>S: Hold 5A
    S->>D: Lock the flight row
    B->>S: Hold 5A on the same flight
    S->>D: Second transaction waits
    D-->>S: First allocation committed
    S-->>A: PNR and expiry time
    D-->>S: Second transaction sees 5A taken
    S-->>B: HTTP 409 · Choose another seat

The database lock lasts for the transaction. The seat hold lasts through checkout. Once the transaction commits, an allocation record keeps the seat reserved. The customer can take time to pay without keeping a database connection open.

Failure case

How AeroNexus handles it

Two requests claim the same seat

The service locks the flight row. A composite primary key on (flight, seat) also enforces one active claim.

The return seat is already taken

Both legs and all passengers share a transaction. The outbound seat stays available if the booking fails.

The browser loses the response

A matching request key and payload return the original PNR. A changed payload with the same key is rejected.

A customer abandons checkout

Reads ignore expired holds. A new request can reclaim the seat immediately, and a scheduled task clears old allocations.

A customer cancels

The service releases the seats and preserves the trip history and refund record.

Design trade-off — Locking a flight keeps group bookings and pricing consistent. Requests for different seats on that same flight can also wait for one another. The 100-request test checks correctness under contention. It does not measure requests per second.

Reservation transactions · Inventory queries · Database constraints

How a fare is calculated

For a ₹3,110 economy ticket, 5 kg of extra baggage adds ₹550. The FLY10 discount removes ₹366 from ₹3,660, bringing the total to ₹3,294. The backend recalculates every quote using Java BigDecimal before accepting a hold.

<details>
<summary><strong>Cabin, demand pricing and checkout rules</strong></summary>

Seats — Business rows 1–2 add ₹3,200 per seat. Rows 3–8 are economy.

Baggage — Each traveller gets 15 kg. An extra 5 or 10 kg costs ₹110 per kg per flight.

Demand — The base fare rises 10% at 24 allocated seats and 25% at 36. A stale quote must be reviewed again.

Offer — FLY10 gives 10% off, capped at ₹1,500 per booking.

Check-in — Each flight opens 48 hours before departure and closes 30 minutes before. A return journey can have one boarding pass and one pending e-ticket.

Cancellation — Customer cancellation closes 30 minutes before the first departure. This demo refunds the full confirmed itinerary.

</details>

Architecture

One Spring Boot application serves the compiled React interface and the REST API. Flyway initializes the relational schema. Local development defaults to file-backed H2, with PostgreSQL available through Docker Compose.

Component

Implementation

Web interface

React, TypeScript and Vite

Booking API

Java 21, Spring MVC and QR generation

Accounts

BCrypt password hashes, server-side sessions and customer/admin permissions

Persistence

Spring JDBC, Flyway, H2 and PostgreSQL

Deployment

Multi-stage Docker build with a Java 21 runtime hosted on Railway

Run locally

Clone the source and choose one of the following options.

git clone https://github.com/Aman4138/AeroNexusAirlineReservationSystem.git
cd AeroNexusAirlineReservationSystem

Docker

docker build -t aeronexus .
docker run --rm --name aeronexus -p 127.0.0.1:8080:8080 -v aeronexus-data:/app/data aeronexus

Open AeroNexus on localhost after startup. The named volume keeps local H2 data between runs. Use Ctrl+C to stop the server.

<details>
<summary><strong>Build from source on Windows, macOS or Linux</strong></summary>

Install JDK 21 and Node.js 22 or 24 with npm. The Maven Wrapper is included. A fresh clone needs a build because Git excludes the generated JAR and compiled frontend.

Windows PowerShell

.\scripts\build.ps1
.\Start-AeroNexus.cmd

Linux or macOS

sh scripts/build.sh
java -Xmx384m -jar AeroNexus.jar

If you already have a distribution that includes AeroNexus.jar, skip the build. Use the Windows launcher or the Java command above.

For local operator access, sign in as ops@aeronexus.test using the generated password shown in the local console. Set AERO_ADMIN_PASSWORD privately to supply your own password instead. Keep passwords and logs out of Git.

</details>

<details>
<summary><strong>Use PostgreSQL instead of H2</strong></summary>

Build the JAR, stop the app and run the following in PowerShell from the project root with Docker Compose available.

$env:DB_PASSWORD = Read-Host 'Local PostgreSQL password'
docker compose up -d --wait db
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/aeronexus'
$env:DB_USER = 'aero'
java -Xmx384m -jar AeroNexus.jar

Reuse the same password with the existing volume. Stop the app and run docker compose stop db when finished. Switching databases does not migrate existing bookings.

</details>

Verification

The same 12 Java tests passed locally against both H2 and PostgreSQL 16. The test suite covers seat contention, rollback, duplicate payments, expiry, price changes and access control.

Test

What it checks

atomicRace

100 virtual threads use one account and distinct request keys to compete for seat 5A

atomicRoundTrip

A return-seat conflict leaves the new outbound seat free

replayAndCancellation

Retried actions produce one capture and one refund

thresholdRaisesFareAndOldPriceIsRejected

An old price cannot bypass the occupancy threshold

Run the tests from the repository root.

Set-Location backend
.\mvnw.cmd test
Set-Location ..

On Linux or macOS, use (cd backend && sh ./mvnw test). For a PostgreSQL test run, set TEST_DATABASE, TEST_USER and TEST_PASSWORD for a fresh, disposable database.

Browser test and interview guide · API examples · Design trade-offs

<div align="center">

Explore AeroNexus ↗   ·   Aman4138

</div>