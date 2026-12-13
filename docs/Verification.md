# Verification and interview guide

## What was tested

The release was exercised on Linux with Java 21. The same 12 JUnit methods ran against two clean databases. PostgreSQL was a local server process. The release check did not require Docker.

| Check | Result |
| --- | --- |
| H2 in PostgreSQL compatibility mode | 12 passed, 0 failed, 0 skipped |
| PostgreSQL 16.2 | 12 passed, 0 failed, 0 skipped |
| Contention on one flight seat | Exactly one successful hold and 99 seat conflicts per run |
| TypeScript type check and Vite production build | Passed |
| Packaged server in Chromium | Round trip, discount, payment decline and retry, QR display, history, cancellation and refund passed |
| Operator browser workflow | Delay, schedule and cancel a departure passed |
| Group booking | Two passengers, extra bag and reuse of a released seat passed |
| Mobile-width search page | Verified layout at 390 CSS pixels |

The race uses 100 Java virtual threads released from a latch, distinct request keys, one test account, one server and eight database connections. It calls the transactional service directly. Do not present this result as a requests-per-second benchmark.

Other tests exercise duplicate-seat rejection, replay with a conflicting payload, expired holds, ownership, active session logout, operator authorization, early check-in rejection, price thresholds, wrong totals, group atomicity, repeated cancellation and cleanup.

The Windows command launcher, PowerShell scripts, GitHub-hosted workflow and Docker Compose startup were not executed here. The Windows runtime archive from Adoptium was downloaded separately and its SHA-256 matched the digest in the launcher. Browser printing relies on the host print dialog. No external payment or airline system was used.

## Repeat the checks

- From backend with a full JDK 21, run `.\mvnw.cmd test` on Windows or `sh mvnw test` on Linux and macOS. Without overrides this uses a fresh H2 database.
- For PostgreSQL, configure TEST_DATABASE, TEST_USER and TEST_PASSWORD for a new disposable database, then run the same tests. TEST_DATABASE must be a JDBC URL. Never point the test suite at a real or personal database. Tests modify inventory and create accounts.
- For the optional end-to-end suite, install Python 3.11 or 3.12 and run the commands below at project root. Python is only used to drive Chromium for this test. Ensure Java 21 is on PATH, port 18081 is free and the root JAR is present.

```powershell
python -m pip install playwright
python -m playwright install chromium
python scripts/browser_test.py
```

The script starts the JAR with an isolated temporary working directory, uses a random operator password and shuts down after the run. Set CHROME_BIN to use a locally installed compatible Chromium executable.

## Explain the project in an interview

**Why does a screen showing a free seat not guarantee a reservation?** The passenger can spend minutes choosing. Search is a snapshot. The backend must check availability and price again under a lock and return a conflict when the snapshot is stale.

**What if a user loses the network after clicking Hold?** The booking stores a client-generated request key per account and a fingerprint. An identical replay returns the original reservation. A reused key with a changed payload is rejected. After reloading, the customer can check My trips before attempting a new reservation.

**What happens when the return seat is already occupied?** The server obtains flight locks in sorted order and validates all seats. Ticket creation and allocation for both legs are one transaction. The atomicRoundTrip test confirms that an unsuccessful return choice does not leave a new outbound seat allocated.

**Why use both database locks and a unique constraint?** The lock protects the read, fare calculation and multi-row update. The key on flight and seat is the last safeguard against two active claims. Historical tickets do not own inventory after cancellation.

**What would you improve for a large deployment?** Measure the latency of busy flights, isolate the search read model, paginate bookings, make schedule generation a single coordinated task, and implement signed asynchronous payment callbacks with durable reconciliation. Keep seat ownership authoritative in the transactional database.

## Portfolio wording

After reviewing and running the code, you can describe the work accurately as a Java 21 and Spring Boot airline simulator with a React seat map, transactional group reservations, expiring holds and a tested single-winner race across 100 concurrent hold attempts. Be ready to explain the SQL, tests, limitations and any AI assistance you used.
