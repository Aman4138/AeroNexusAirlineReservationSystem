# AeroNexus

**A Java 21 airline reservation simulator with a passenger portal and a flight operations console.**

Search 56 non-stop routes across eight airports, reserve up to four seats per leg, simulate a payment, then check in and print a demo pass. A group succeeds or fails together, even if someone else tries to claim the same seat.

## Start here on Windows x64

1. Extract the entire ZIP to a writable folder, preferably on F: if your C: drive has little space. Open the folder containing `AeroNexus.jar`.
2. Double-click **Start-AeroNexus.cmd**. The launcher looks for Java 21 in the project, JAVA_HOME and PATH. If needed, choose **Y** to download a local Windows x64 Temurin 21 runtime from the Eclipse Adoptium GitHub release. The launcher checks the SHA-256 digest before extracting to `.runtime`. This needs internet once. No administrator access, PATH changes or removal of Java 17 is required.
3. Keep the console open. Allow the sample schedule to load. Open **http://127.0.0.1:8080**. If the search is empty during first startup, give it a few seconds and click Search again.
4. Choose a flight and click **Create an account**. Use a fictional name, a test email and a unique demo password of at least 10 characters. There is no email verification.
5. Stop with Ctrl+C. Relaunch in the same folder to reopen your saved data.

**Manual start** with Java 21 on Windows, Linux or macOS

```sh
java -version
java -Xmx384m -jar AeroNexus.jar
```

If the Windows download is unavailable, use a Java 21 distribution from [Eclipse Adoptium](https://adoptium.net/temurin/releases/?version=21). Run its java executable directly. For example, in PowerShell with a JDK extracted at the indicated location

```powershell
& 'F:\DevTools\Java\jdk-21\bin\java.exe' -Xmx384m -jar .\AeroNexus.jar
```

If port 8080 is occupied, set `$env:PORT = '8090'` in PowerShell and launch `.\Start-AeroNexus.cmd` from that session. Open the printed port. One server instance per H2 data folder is supported.

## Five-minute demonstration

| Step | What to try | Expected result |
| --- | --- | --- |
| Search | Select tomorrow, New Delhi to Mumbai, round trip | Pick a separate outbound and return flight |
| Build a booking | Choose 3A outbound and 2F on return, add a bag, apply FLY10 | Business seat, baggage and discount update the total |
| Race for a seat | Hold the booking. Search in a private window using a second account | The allocated seat is disabled. A stale request for it is rejected |
| Checkout | Simulate a decline and then approve the demo payment | The same PNR is retained and only one payment is captured |
| Check in | Click Check in for the eligible segment | A QR code appears. Print / Save PDF uses the browser print dialog |
| Cancel | Open My trips, find the PNR and cancel before cutoff | An entry records the simulated refund. Both legs are released |
| Operations | Sign out and use the operator account below | Inspect activity, schedule a flight, delay a departure or cancel it |

**Operator access** uses `ops@aeronexus.test` and the generated password on the console line beginning `Local demo operator`. It changes on restart and old operator sessions are invalidated. Keep the console private. To set your own demo password, supply `AERO_ADMIN_PASSWORD` before starting. When supplied, it is not printed.

Choose the route and date under **Operations**, then **Schedule a flight**. Try AN1234, 15:45 tomorrow, 125 minutes, ₹3,800, gate C5. Numbers must be AN plus four digits and unique for that date. The seeded flights use three digits. A delay adds 30 minutes. An airline cancellation cancels the entire active itinerary and returns the full simulated price, including for a return booking. This simplified policy is for demonstration.

## Rules to know

- On each startup the demo fills missing departures from today through the next 30 days. The timetable, fares, gates, seat plan, airline and payment records are fictional. For an app left running across dates, restart to extend the schedule.
- Flights display origin and destination local times. A return departure must be at least one hour after outbound arrival. All monetary values are INR.
- Rows 1 and 2 cost ₹3,200 extra per seat. Rows 3 to 8 are economy. Each traveller gets 15 kg plus optional 5 or 10 kg at ₹110/kg per flight.
- Base fares rise 10% at 24 allocated seats and 25% at 36. FLY10 discounts 10% up to ₹1,500. The backend verifies the total. If occupancy changes, refresh the seat map and review the revised price.
- A hold lasts at most 10 minutes. Sales and checkout close 30 minutes before takeoff. A decline keeps a valid hold available for a retry.
- Check-in opens 48 hours before each departure and closes 30 minutes before. For a later return flight, revisit My trips when check-in opens. QR codes only encode a demo ticket reference.
- Customer cancellation closes 30 minutes before the first flight. Cancelled bookings stay in history. The demo has no partial refunds, seat changes or rescheduling of a single traveller.

## Build and inspect

The prebuilt JAR contains the UI and server. No npm, Python, Maven installation, Docker or database server is needed to run it. Source development needs a full JDK 21, Node.js 22 or 24 with npm, and network access on the first build. The Maven 3.9.9 wrapper is included.

| Location | Purpose |
| --- | --- |
| backend/src/main/java/com/aeronexus | Spring Boot API, accounts, schedules and reservation transactions |
| backend/src/main/resources/db/migration | Flyway schema with database-level seat uniqueness |
| backend/src/test | 12 Java tests for booking, concurrency, authorization, pricing and API behavior |
| frontend/src | React, TypeScript, cabin selector, trip documents and operator console |
| scripts | Rebuild helpers and optional browser tests |
| docs | Architecture, API reference, tests and interview notes |
| compose.yaml | Optional PostgreSQL 16 for development |
| .github/workflows/verify.yml | CI definition that runs the build and both database suites |

**Windows rebuild** from the project root with JDK 21 active and the running JAR stopped

```powershell
.\scripts\build.ps1
```

The PowerShell script stores its Maven and npm caches under the project. If local script execution is restricted, run the individual build commands below. They use the default cache locations.

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run build
Set-Location ..\backend
.\mvnw.cmd clean verify
Copy-Item .\target\aeronexus-backend-1.0.0.jar ..\AeroNexus.jar
Set-Location ..
```

**Linux/macOS rebuild** with `sh scripts/build.sh`. Vite emits bundled assets into the backend static resources. Always build the UI before packaging from a clean source checkout. For hot reload, start the server on port 8080, then run `npm run dev` in frontend after installing dependencies.

## Optional PostgreSQL mode

Use this only when Docker has adequate disk and memory. Docker images and volumes live wherever your Docker engine stores data. Extracting this project on F: alone does not relocate them.

In a fresh PowerShell window at the project root, set the same local database password each time. Use a unique demo password.

```powershell
$env:DB_PASSWORD = Read-Host 'Local PostgreSQL password'
docker compose up -d --wait db
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/aeronexus'
$env:DB_USER = 'aero'
.\Start-AeroNexus.cmd
```

Stop with Ctrl+C and use `docker compose stop db`. The named volume preserves data. Open a new shell without these variables to return to H2. No data is automatically transferred between database modes. Flyway initializes both databases.

## Scope and privacy

This is a local portfolio application. Keep the default loopback binding. Use synthetic passenger data and passwords. The database contains names and email addresses. Never commit the data directory or terminal logs. All times, prices and ticket codes are for simulation. There are no live airline calls, real charges, emails or airport credentials.

Read [Architecture](docs/Architecture.md), [API](docs/API.md) and [Verification and interview guide](docs/Verification.md) for details and limitations.
