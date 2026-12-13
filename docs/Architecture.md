# Architecture and trade-offs

## Runtime

The project is a single Spring Boot application. React and TypeScript compile to local assets served by the same origin. Spring Web MVC uses Java 21 virtual threads for request handling. JDBC and SQL keep row locks, constraints and transaction boundaries explicit. Flyway owns schema changes. The connection pool permits up to eight concurrent database connections, so many application threads can wait for a smaller number of database operations.

```mermaid
flowchart TD
  UI["React passenger and operator screens"] --> API["Spring MVC and browser headers"]
  API --> ID["Accounts and sessions"]
  API --> Search["Flight search and scheduling"]
  API --> Booking["Booking API"]
  Booking --> Service["Reservation transactions"]
  Service --> Search
  Timer["Expiry worker"] --> Service
  ID --> DB["H2 file or PostgreSQL"]
  Search --> DB
  Service --> DB
```

## Data model

| Table | Invariant or purpose |
| --- | --- |
| accounts, sessions | Unique normalized email, BCrypt password digest, customer or admin role. The browser gets a random session token and the database stores a SHA-256 digest. |
| airports, flights | Each flight row represents one dated departure. Store epoch seconds and render with airport IANA time zones. |
| bookings | A PNR belongs to one account. An account and request key identify one hold attempt. A hash of the request detects conflicting replays. |
| tickets | Historical passenger, flight, cabin seat, baggage and price snapshot for each segment. Ticket rows are provisional during the hold. |
| allocations | The composite key (flight, seat) allows one current claim. Its foreign key requires the matching ticket in that same booking. |
| payments | At most one record per PNR and kind. Repeated simulated declines are collapsed. |
| activity | Booking history and operator actions in insertion order. This is application history with no tamper-proof guarantee. |

## A race for seat 3A

1. Two customers may see the seat available in search. The search screen is a snapshot.
2. Each hold request opens a transaction. Flight IDs are sorted before locking so overlapping round trips use the same order. The service locks each flight with SELECT FOR UPDATE.
3. Check the request key, booking cutoff, expired claims, route pairing, passenger names, selected seats, current fare and expected amount.
4. Insert the booking, provisional tickets, claims and activity entry together. Any validation or database failure rolls back all legs. The allocation primary key also rejects collisions at the database level.
5. A waiting transaction observes the committed seat and receives a conflict. Repeating the original successful request with the same key and payload returns the original PNR.
6. Expiration is checked on reads and writes. A scheduled job releases old claims in batches of 200 roughly once per minute. A new request can reclaim expired inventory immediately.

This design serializes writes for different seats on the same flight. That is a deliberate cost of calculating an occupancy-based price and allocating groups atomically. A higher-volume system could maintain versioned fare buckets and lock individual seat rows in a fixed order. The included contention test measures correctness for a specific race, not throughput.

## Lifecycle

```mermaid
stateDiagram-v2
    [*] --> HELD: reserve all segments
    HELD --> HELD: simulated decline
    HELD --> EXPIRED: deadline passes
    HELD --> CANCELLED: release
    HELD --> CONFIRMED: simulated capture
    CONFIRMED --> CANCELLED: full simulated refund
```

Check-in is a flag on individual tickets. A future return segment can remain unchecked while the outbound boarding pass is available. An airline cancellation refunds the complete active booking even if some legs have departed. There is no real settlement.

## Engineering boundaries

- One deployment and one database minimize local setup. Separate database accounts, a message broker, Redis and an external identity provider are unnecessary for the demo.
- Server-side sessions use HttpOnly, SameSite=Strict cookies with eight-hour expiry. Mutations require a custom same-origin header. Controllers check roles and the reservation service verifies ownership. Startup generates a local operator credential. The default HTTP binding is loopback only.
- The catalog uses a fixed 48-seat layout and seeded direct flights. It does not resolve aircraft assignments, schedule conflicts, connections or disruptions across connecting itineraries. Delays can invalidate prior schedules and require manual review.
- The application lists personal trips with per-booking detail queries. Add paginated projections and load tests before scaling. Keep one instance for demo seeding and operator initialization.
- Before a public deployment, review dependencies, move credential handling off the console, configure HTTPS, enforce abuse limits, protect personal records, add recovery and monitoring, and review authorization and data retention. An actual payment integration needs signed callbacks, reconciliation, durable delivery and a policy for captures received after expiration.
