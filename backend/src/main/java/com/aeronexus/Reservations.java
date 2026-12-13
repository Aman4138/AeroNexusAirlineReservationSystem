package com.aeronexus;

import static com.aeronexus.Rejection.*;

import com.aeronexus.Accounts.User;
import com.aeronexus.Flights.Flight;
import java.math.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Reservations {

    record Passenger(String name, int bags, List<String> seats) {}

    record Request(
        String key,
        List<String> flights,
        List<Passenger> passengers,
        String promo,
        BigDecimal expected
    ) {}

    record Quote(BigDecimal total, BigDecimal discount) {}

    private final JdbcTemplate db;
    private final Flights schedule;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    Reservations(JdbcTemplate db, Flights schedule, Clock clock) {
        this.db = db;
        this.schedule = schedule;
        this.clock = clock;
    }

    private long now() {
        return clock.instant().getEpochSecond();
    }

    private String reference() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder ref = new StringBuilder();
        for (int i = 0; i < 8; i++) ref.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return ref.toString();
    }

    private void log(String pnr, User u, String event) {
        db.update(
            "insert into activity(pnr,actor,description,created) values(?,?,?,?)",
            pnr,
            u.id(),
            event,
            now()
        );
    }

    private void payment(String pnr, String kind, BigDecimal amount) {
        db.update("insert into payments(pnr,kind,amount,created) values(?,?,?,?)", pnr, kind, amount, now());
    }

    // Locks are taken in deterministic order across journeys, including return journeys.
    private Map<String, Flight> lockFlights(Collection<String> ids) {
        Map<String, Flight> locked = new HashMap<>();
        for (String id : new TreeSet<>(ids)) locked.put(id, schedule.get(id, true));
        return locked;
    }

    private void expire(String flight, long t) {
        var stale = db.queryForList(
            """
            select b.pnr from bookings b join allocations a on b.pnr=a.pnr
            where a.flight=? and b.state='HELD' and b.expires<=? order by b.pnr
            """,
            String.class,
            flight,
            t
        );
        for (String pnr : stale) {
            if (
                db.update(
                    "update bookings set state='EXPIRED' where pnr=? and state='HELD' and expires<=?",
                    pnr,
                    t
                ) > 0
            ) db.update("delete from allocations where pnr=?", pnr);
        }
    }

    private static Quote quote(Request r, Map<String, Flight> locked) {
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < r.flights.size(); i++) {
            Flight f = locked.get(r.flights.get(i));
            Set<String> seats = new HashSet<>();
            for (Passenger p : r.passengers) {
                require(p != null, "Missing passenger.");
                Accounts.cleanName(p.name);
                require(p.bags == 0 || p.bags == 5 || p.bags == 10, "Invalid baggage allowance.");
                require(
                    p.seats != null && p.seats.size() == r.flights.size(),
                    "Choose a seat on every flight."
                );
                String s = p.seats.get(i);
                require(
                    s != null && s.matches("[1-8][A-F]") && seats.add(s),
                    "Choose a different seat for each passenger."
                );
                ensure(!f.taken().contains(s), "Seat " + s + " was just taken. Choose another seat.");
                sum = sum.add(f.price(s, p.bags));
            }
        }
        require("".equals(r.promo) || "FLY10".equals(r.promo), "Invalid offer code.");
        BigDecimal discount = r.promo.isEmpty()
            ? BigDecimal.ZERO
            : sum.movePointLeft(1).min(BigDecimal.valueOf(1500));
        return new Quote(sum.subtract(discount).setScale(2, RoundingMode.HALF_UP), discount);
    }

    @Transactional
    public String hold(User u, Request r) {
        require(r.key != null && r.key.matches("[A-Za-z0-9-]{12,60}"), "Invalid request key.");
        require(
            r.flights != null &&
                r.flights.size() >= 1 &&
                r.flights.size() <= 2 &&
                r.flights.stream().allMatch(Objects::nonNull) &&
                new HashSet<>(r.flights).size() == r.flights.size(),
            "Select outbound and optional return flights."
        );
        require(
            r.passengers != null && !r.passengers.isEmpty() && r.passengers.size() <= 4,
            "Add one to four travellers."
        );
        String hash = Accounts.hash(r.toString());
        var locked = lockFlights(r.flights);
        var prior = db.queryForList(
            "select pnr,fingerprint from bookings where account_id=? and request_key=?",
            u.id(),
            r.key
        );
        if (!prior.isEmpty()) {
            ensure(
                hash.equals(prior.getFirst().get("fingerprint")),
                "Request key already used for another booking."
            );
            return (String) prior.getFirst().get("pnr");
        }
        long t = now();
        for (String id : new TreeSet<>(r.flights)) {
            var f = locked.get(id);
            ensure(
                !f.state().equals("CANCELLED") && f.dep() > t + 1800,
                "Booking has closed for this flight."
            );
            expire(id, t);
        }
        if (r.flights.size() == 2) {
            Flight a = locked.get(r.flights.getFirst()),
                b = locked.get(r.flights.getLast());
            require(
                a.origin().equals(b.destination()) &&
                    a.destination().equals(b.origin()) &&
                    b.dep() >= a.arr() + 3600,
                "Return flight must depart at least an hour after arrival on the reverse route."
            );
        }
        Quote q = quote(r, locked);
        ensure(
            r.expected != null && r.expected.compareTo(q.total) == 0,
            "The fare changed. Search again to review the updated price."
        );
        String pnr = reference();
        long checkoutDeadline = locked
            .values()
            .stream()
            .mapToLong(f -> f.dep() - 1800)
            .min()
            .orElseThrow();
        long expires = Math.min(t + 600, checkoutDeadline);
        db.update(
            """
            insert into bookings(pnr,account_id,request_key,fingerprint,state,created,expires,total,discount,promo)
            values(?,?,?,?,'HELD',?,?,?,?,?)
            """,
            pnr,
            u.id(),
            r.key,
            hash,
            t,
            expires,
            q.total,
            q.discount,
            r.promo
        );
        int count = 0;
        for (int i = 0; i < r.flights.size(); i++) {
            Flight f = locked.get(r.flights.get(i));
            for (Passenger p : r.passengers) {
                String seat = p.seats.get(i);
                db.update(
                    "insert into tickets(code,pnr,flight,passenger,seat,baggage,price) values(?,?,?,?,?,?,?)",
                    "AN-" + pnr + "-" + ++count,
                    pnr,
                    f.id(),
                    p.name.strip(),
                    seat,
                    p.bags,
                    f.price(seat, p.bags)
                );
                db.update("insert into allocations values(?,?,?)", f.id(), seat, pnr);
            }
        }
        log(pnr, u, "Seats reserved pending checkout");
        return pnr;
    }

    private Map<String, Object> find(User u, String pnr, boolean lock) {
        var rows = db.queryForList(
            "select pnr,state,created,expires,total,discount,promo from bookings where pnr=? and account_id=?" +
                (lock ? " for update" : ""),
            pnr,
            u.id()
        );
        if (rows.isEmpty()) throw new Rejection(404, "Booking not found.");
        var row = rows.getFirst();
        if ("HELD".equals(row.get("state")) && (long) row.get("expires") <= now()) row.put(
            "state",
            "EXPIRED"
        );
        return row;
    }

    @Transactional(
        readOnly = true,
        isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ
    )
    public Map<String, Object> detail(User u, String pnr) {
        var row = find(u, pnr, false);
        row.put("now", now());
        row.put(
            "tickets",
            db.queryForList(
                """
                select t.*,f.number_code,f.origin,f.destination,f.dep,f.arr,f.gate,f.state as flight_state
                from tickets t join flights f on f.id=t.flight where t.pnr=? order by t.code
                """,
                pnr
            )
        );
        row.put(
            "events",
            db.queryForList("select description,created from activity where pnr=? order by id", pnr)
        );
        row.put(
            "payments",
            db.queryForList("select kind,amount,created from payments where pnr=? order by id", pnr)
        );
        return row;
    }

    List<String> list(User u) {
        return db.queryForList(
            "select pnr from bookings where account_id=? order by created desc,pnr",
            String.class,
            u.id()
        );
    }

    @Transactional
    public void change(User u, String pnr, String action) {
        find(u, pnr, false);
        var ids = db.queryForList("select distinct flight from tickets where pnr=?", String.class, pnr);
        var flights = lockFlights(ids);
        var b = find(u, pnr, true);
        var state = (String) b.get("state");
        var total = (BigDecimal) b.get("total");
        long dep = flights.values().stream().mapToLong(Flight::dep).min().orElseThrow();
        if (action.equals("cancel")) {
            if (state.equals("CANCELLED")) return;
            ensure(state.equals("HELD") || state.equals("CONFIRMED"), "This booking has expired.");
            ensure(dep > now() + 1800, "Cancellation closes 30 minutes before the first flight.");
            cancel(u, pnr, state, total, "Cancelled by traveller");
            return;
        }
        if (action.equals("checkin")) {
            ensure(state.equals("CONFIRMED"), "Confirm your booking first.");
            int updated = db.update(
                """
                update tickets set checked_in=true where pnr=? and checked_in=false and flight in
                (select id from flights where dep>? and dep<=? and state<>'CANCELLED')
                """,
                pnr,
                now() + 1800,
                now() + 48 * 3600
            );
            ensure(
                updated > 0,
                "No remaining flights in the check-in window (48 hours to 30 minutes before departure)."
            );
            log(pnr, u, "Checked in for " + updated + " ticket(s)");
            return;
        }
        require(action.equals("pay") || action.equals("decline"), "Unknown operation.");
        if (state.equals("CONFIRMED") && action.equals("pay")) return;
        ensure(state.equals("HELD") && dep > now() + 1800, "This hold expired or checkout closed.");
        if (action.equals("decline")) {
            if (
                db.queryForObject(
                    "select count(*) from payments where pnr=? and kind='DECLINE'",
                    Integer.class,
                    pnr
                ) == 0
            ) {
                payment(pnr, "DECLINE", total);
                log(pnr, u, "Simulated decline • no charge");
            }
            return;
        }
        db.update("update bookings set state='CONFIRMED' where pnr=?", pnr);
        payment(pnr, "CAPTURE", total);
        log(pnr, u, "Demo payment approved • tickets issued");
    }

    private void cancel(User u, String pnr, String state, BigDecimal total, String reason) {
        db.update("update bookings set state='CANCELLED' where pnr=?", pnr);
        db.update("delete from allocations where pnr=?", pnr);
        if (state.equals("CONFIRMED")) payment(pnr, "REFUND", total);
        log(pnr, u, reason + (state.equals("CONFIRMED") ? " • full simulated refund" : ""));
    }

    @Transactional
    public void operate(User u, String id, String action) {
        if (!"ADMIN".equals(u.role())) throw new Rejection(403, "Operator access required.");
        var f = schedule.get(id, true);
        ensure(!f.state().equals("CANCELLED") && f.dep() > now(), "Flight has closed.");
        if (action.equals("delay")) {
            db.update("update flights set state='DELAYED',dep=dep+1800,arr=arr+1800 where id=?", id);
        } else if (action.equals("cancel")) {
            db.update("update flights set state='CANCELLED' where id=?", id);
        } else throw new Rejection(400, "Invalid operation.");
        var affected = db.queryForList(
            "select distinct pnr from allocations where flight=? order by pnr",
            String.class,
            id
        );
        for (String p : affected) {
            var b = db.queryForMap("select * from bookings where pnr=? for update", p);
            String state = (String) b.get("state");
            if (!List.of("CONFIRMED", "HELD").contains(state)) continue;
            if (state.equals("HELD") && (long) b.get("expires") <= now()) continue;
            if (action.equals("cancel")) cancel(
                u,
                p,
                state,
                (BigDecimal) b.get("total"),
                f.number() + " cancelled by airline"
            );
            else log(p, u, f.number() + " delayed by 30 minutes");
        }
        log(null, u, action + " • " + id);
    }

    // Reclaim abandoned reservations even when no one searches that route again.
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000, initialDelay = 60000)
    @Transactional
    public void releaseExpired() {
        long t = now();
        for (String pnr : db.queryForList(
            "select pnr from bookings where state='HELD' and expires<=? order by pnr limit 200",
            String.class,
            t
        )) {
            if (
                db.update(
                    "update bookings set state='EXPIRED' where pnr=? and state='HELD' and expires<=?",
                    pnr,
                    t
                ) > 0
            ) db.update("delete from allocations where pnr=?", pnr);
        }
    }

    Map<String, Object> metrics() {
        return Map.of(
            "confirmed",
            db.queryForObject("select count(*) from bookings where state='CONFIRMED'", Long.class),
            "sales",
            db.queryForObject(
                "select coalesce(sum(total),0) from bookings where state='CONFIRMED'",
                BigDecimal.class
            ),
            "held",
            db.queryForObject(
                "select count(*) from bookings where state='HELD' and expires>?",
                Long.class,
                now()
            ),
            "refunds",
            db.queryForObject(
                "select coalesce(sum(amount),0) from payments where kind='REFUND'",
                BigDecimal.class
            ),
            "routes",
            db.queryForList(
                """
                select f.origin,f.destination,count(*) as sold from tickets t join bookings b on t.pnr=b.pnr
                join flights f on t.flight=f.id where b.state='CONFIRMED' group by f.origin,f.destination order by sold desc limit 6
                """
            ),
            "activity",
            db.queryForList("select pnr,description,created from activity order by id desc limit 15")
        );
    }
}
