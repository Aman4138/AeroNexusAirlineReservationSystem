package com.aeronexus;

import static com.aeronexus.Rejection.*;

import jakarta.servlet.http.HttpServletRequest;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class Flights {

    record Airport(String code, String city, String zone) {}

    record Flight(
        String id,
        String number,
        String origin,
        String destination,
        long dep,
        long arr,
        BigDecimal fare,
        String gate,
        String state,
        List<String> taken
    ) {
        BigDecimal price(String seat, int bags) {
            return fare.add(new BigDecimal(seat.charAt(0) <= '2' ? 3200 : 0)).add(new BigDecimal(bags * 110));
        }
    }

    private final JdbcTemplate db;
    private final Clock clock;
    private final Accounts accounts;

    Flights(JdbcTemplate db, Clock clock, Accounts accounts) {
        this.db = db;
        this.clock = clock;
        this.accounts = accounts;
    }

    record NewFlight(
        String number,
        String origin,
        String destination,
        LocalDateTime departure,
        int minutes,
        BigDecimal fare,
        String gate
    ) {}

    @PostMapping("/ops/flights")
    @Transactional
    public Flight create(@RequestBody NewFlight input, HttpServletRequest request) {
        var actor = accounts.admin(request);
        require(
            input.number != null && input.number.matches("AN[0-9]{4}"),
            "Use AN followed by four digits."
        );
        require(input.gate != null && input.gate.matches("[A-Z][0-9]{1,2}"), "Enter a gate such as C5.");
        require(
            input.fare != null &&
                input.fare.scale() <= 2 &&
                input.fare.compareTo(BigDecimal.valueOf(500)) >= 0 &&
                input.fare.compareTo(BigDecimal.valueOf(150000)) <= 0,
            "Enter a base fare between 500 and 150000."
        );
        require(input.minutes >= 45 && input.minutes <= 600, "Duration must be 45 to 600 minutes.");
        var ports = airports();
        Airport from = ports
            .stream()
            .filter(a -> a.code.equals(input.origin))
            .findFirst()
            .orElseThrow(() -> new Rejection(400, "Invalid departure airport."));
        require(
            !from.code.equals(input.destination) &&
                ports.stream().anyMatch(a -> a.code.equals(input.destination)),
            "Choose two different airports."
        );
        require(input.departure != null, "Enter a departure date and time.");
        var zone = ZoneId.of(from.zone);
        long dep = input.departure.atZone(zone).toEpochSecond();
        long now = clock.instant().getEpochSecond();
        require(
            dep > now + 3600 &&
                !input.departure.toLocalDate().isAfter(LocalDate.now(clock.withZone(zone)).plusDays(30)),
            "Schedule at least an hour ahead within the next 30 days."
        );
        String id = input.number + "-" + input.departure.toLocalDate();
        db.update(
            "insert into flights(id,number_code,origin,destination,dep,arr,fare,gate) values(?,?,?,?,?,?,?,?)",
            id,
            input.number,
            from.code,
            input.destination,
            dep,
            dep + input.minutes * 60L,
            input.fare,
            input.gate
        );
        db.update(
            "insert into activity(actor,description,created) values(?,?,?)",
            actor.id(),
            "Scheduled " + id + " " + from.code + " to " + input.destination,
            now
        );
        return get(id, false);
    }

    @GetMapping("/airports")
    List<Airport> airports() {
        return db.query("select * from airports order by city", (r, i) ->
            new Airport(r.getString(1), r.getString(2), r.getString(3))
        );
    }

    @Bean
    ApplicationRunner schedule() {
        return args -> {
            var ports = airports();
            var existing = new HashSet<>(db.queryForList("select id from flights", String.class));
            List<Object[]> batch = new ArrayList<>();
            for (int a = 0; a < ports.size(); a++) for (int b = 0; b < ports.size(); b++) {
                if (a == b) continue;
                var from = ports.get(a);
                var to = ports.get(b);
                var zone = ZoneId.of(from.zone);
                var today = LocalDate.now(clock.withZone(zone));
                boolean international = from.code.equals("DXB") || to.code.equals("DXB");
                int duration = international ? 215 : 85 + Math.abs(a - b) * 10;
                if (Set.of(from.code, to.code).equals(Set.of("DEL", "BOM"))) duration = 130;
                for (int day = 0; day <= 30; day++) for (int slot = 0; slot < 3; slot++) {
                    String num = "AN" + (100 + a * 30 + b * 3 + slot);
                    String id = num + "-" + today.plusDays(day);
                    if (existing.contains(id)) continue;
                    long dep = today
                        .plusDays(day)
                        .atTime(6 + slot * 6, 15 + 5 * (a % 6))
                        .atZone(zone)
                        .toEpochSecond();
                    int fare = (international ? 11000 : 2850) + Math.abs(a - b) * 260 + slot * 375;
                    batch.add(new Object[] {
                        id,
                        num,
                        from.code,
                        to.code,
                        dep,
                        dep + duration * 60L,
                        fare,
                        "B" + (4 + a + slot),
                    });
                }
            }
            if (!batch.isEmpty()) db.batchUpdate(
                "insert into flights(id,number_code,origin,destination,dep,arr,fare,gate) values(?,?,?,?,?,?,?,?)",
                batch
            );
        };
    }

    @GetMapping("/flights")
    List<Flight> search(@RequestParam String from, @RequestParam String to, @RequestParam LocalDate date) {
        var zone = airports()
            .stream()
            .filter(a -> a.code.equals(from))
            .findFirst()
            .orElseThrow(() -> new Rejection(400, "Invalid origin."))
            .zone;
        require(!from.equals(to), "Choose two different airports.");
        var day = date.atStartOfDay(ZoneId.of(zone));
        long now = clock.instant().getEpochSecond();
        return db
            .queryForList(
                "select id from flights where origin=? and destination=? and dep>=? and dep<? and dep>? and state<>'CANCELLED' order by dep",
                String.class,
                from,
                to,
                day.toEpochSecond(),
                day.plusDays(1).toEpochSecond(),
                now + 1800
            )
            .stream()
            .map(id -> get(id, false))
            .toList();
    }

    @GetMapping("/flights/{id}")
    Flight details(@PathVariable String id) {
        return get(id, false);
    }

    Flight get(String id, boolean lock) {
        var list = db.queryForList("select * from flights where id=?" + (lock ? " for update" : ""), id);
        if (list.isEmpty()) throw new Rejection(404, "Flight unavailable.");
        var f = list.getFirst();
        var taken = db.queryForList(
            """
            select a.seat from allocations a join bookings b on a.pnr=b.pnr
            where a.flight=? and (b.state='CONFIRMED' or (b.state='HELD' and b.expires>?)) order by seat
            """,
            String.class,
            id,
            clock.instant().getEpochSecond()
        );
        int multiplier = taken.size() >= 36 ? 125 : taken.size() >= 24 ? 110 : 100;
        BigDecimal price = ((BigDecimal) f.get("fare"))
            .multiply(BigDecimal.valueOf(multiplier, 2))
            .setScale(2, RoundingMode.HALF_UP);
        return new Flight(
            id,
            (String) f.get("number_code"),
            (String) f.get("origin"),
            (String) f.get("destination"),
            (long) f.get("dep"),
            (long) f.get("arr"),
            price,
            (String) f.get("gate"),
            (String) f.get("state"),
            taken
        );
    }
}
