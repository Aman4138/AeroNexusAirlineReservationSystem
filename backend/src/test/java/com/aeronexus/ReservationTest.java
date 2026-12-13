package com.aeronexus;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.aeronexus.Reservations.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
        "spring.datasource.url=${TEST_DATABASE:jdbc:h2:mem:an;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000}",
        "spring.datasource.username=${TEST_USER:sa}",
        "spring.datasource.password=${TEST_PASSWORD:}",
    }
)
@AutoConfigureMockMvc
class ReservationTest {

    @Autowired
    Reservations service;

    @Autowired
    Flights schedule;

    @Autowired
    JdbcTemplate db;

    @Autowired
    MockMvc mvc;

    private Accounts.User user;
    private Flights.Flight outbound;

    @BeforeEach
    void setup() {
        user = new Accounts.User(
            db.queryForObject("select id from accounts where privilege='ADMIN'", Long.class),
            "Operator",
            "ops@aeronexus.test",
            "ADMIN"
        );
        outbound = flight("DEL", "BOM", 1);
    }

    Flights.Flight flight(String a, String b, int day) {
        return schedule.search(a, b, LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(day)).getFirst();
    }

    Request request(String seat) {
        return new Request(
            UUID.randomUUID().toString(),
            List.of(outbound.id()),
            List.of(new Passenger("Test Traveller", 0, List.of(seat))),
            "",
            outbound.fare()
        );
    }

    @Test
    void atomicRace() throws Exception {
        var latch = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 100; i++) results.add(
                pool.submit(() -> {
                    latch.await();
                    try {
                        service.hold(user, request("5A"));
                        return 1;
                    } catch (Rejection e) {
                        assertEquals(409, e.status);
                        assertTrue(e.getMessage().contains("taken"));
                        return 0;
                    }
                })
            );
            latch.countDown();
            int wins = 0;
            for (var f : results) wins += f.get(40, TimeUnit.SECONDS);
            assertEquals(1, wins);
        }
    }

    @Test
    void replayAndCancellation() {
        var req = request("5B");
        String p = service.hold(user, req);
        assertEquals(p, service.hold(user, req));
        service.change(user, p, "decline");
        service.change(user, p, "pay");
        service.change(user, p, "pay");
        service.change(user, p, "checkin");
        service.change(user, p, "cancel");
        service.change(user, p, "cancel");
        assertEquals(3, db.queryForObject("select count(*) from payments where pnr=?", Integer.class, p));
        assertEquals("CANCELLED", service.detail(user, p).get("state"));
        assertNotNull(service.hold(user, request("5B")));
    }

    @Test
    void invalidPrice() {
        var q = request("5C");
        assertThrows(Rejection.class, () ->
            service.hold(user, new Request(q.key(), q.flights(), q.passengers(), "", BigDecimal.ONE))
        );
        assertFalse(schedule.get(outbound.id(), false).taken().contains("5C"));
    }

    @Test
    void expiryAndOwnership() {
        String p = service.hold(user, request("5D"));
        var stranger = new Accounts.User(-1, "Bob", "b@b.com", "CUSTOMER");
        assertThrows(Rejection.class, () -> service.change(stranger, p, "pay"));
        db.update("update bookings set expires=1 where pnr=?", p);
        assertThrows(Rejection.class, () -> service.change(user, p, "pay"));
        assertEquals("EXPIRED", service.detail(user, p).get("state"));
        assertNotNull(service.hold(user, request("5D")));
    }

    @Test
    void atomicRoundTrip() {
        var back = flight("BOM", "DEL", 3);
        var total = outbound.fare().add(back.fare());
        var seats = List.of(outbound.id(), back.id());
        var pass = List.of(new Passenger("Demo User", 0, List.of("7A", "7B")));
        String p = service.hold(user, new Request(UUID.randomUUID().toString(), seats, pass, "", total));
        var next = List.of(new Passenger("Other Person", 0, List.of("7C", "7B")));
        assertThrows(Rejection.class, () ->
            service.hold(user, new Request(UUID.randomUUID().toString(), seats, next, "", total))
        );
        assertFalse(schedule.get(outbound.id(), false).taken().contains("7C"));
        service.change(user, p, "pay");
        service.operate(user, back.id(), "cancel");
        assertFalse(schedule.get(outbound.id(), false).taken().contains("7A"));
        assertEquals("CANCELLED", service.detail(user, p).get("state"));
    }

    @Test
    void publicAndPrivateEndpoints() throws Exception {
        mvc.perform(get("/api/v1/system/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("UP"));
        mvc.perform(get("/api/v1/ops")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/register")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/missing")).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/flights").header("X-Aero", "1")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void duplicateSeatInGroupIsRejected() {
        var two = List.of(new Passenger("Alpha", 0, List.of("8E")), new Passenger("Beta", 5, List.of("8E")));
        assertThrows(Rejection.class, () ->
            service.hold(
                user,
                new Request(UUID.randomUUID().toString(), List.of(outbound.id()), two, "", BigDecimal.ZERO)
            )
        );
        assertFalse(schedule.get(outbound.id(), false).taken().contains("8E"));
    }

    @Test
    void fareBagsAndPromoAreServerPriced() {
        var passengers = List.of(
            new Passenger("Sample Name", 10, List.of("1C")),
            new Passenger("Guest Name", 5, List.of("6C"))
        );
        BigDecimal subtotal = outbound.fare().multiply(BigDecimal.valueOf(2)).add(BigDecimal.valueOf(4850));
        BigDecimal expected = subtotal
            .subtract(subtotal.movePointLeft(1).min(BigDecimal.valueOf(1500)))
            .setScale(2);
        var r = new Request(
            UUID.randomUUID().toString(),
            List.of(outbound.id()),
            passengers,
            "FLY10",
            expected
        );
        String pnr = service.hold(user, r);
        assertEquals(expected, service.detail(user, pnr).get("total"));
        assertThrows(Rejection.class, () ->
            service.hold(user, new Request(r.key(), r.flights(), passengers, "", subtotal))
        );
    }

    @Test
    void expiryWorkerIsRepeatable() {
        String p = service.hold(user, request("6E"));
        db.update("update bookings set expires=0 where pnr=?", p);
        service.releaseExpired();
        service.releaseExpired();
        assertEquals(0, db.queryForObject("select count(*) from allocations where pnr=?", Integer.class, p));
    }

    @Test
    void earlyCheckinIsBlocked() {
        outbound = flight("CCU", "GOI", 5);
        String p = service.hold(user, request("4B"));
        service.change(user, p, "pay");
        assertThrows(Rejection.class, () -> service.change(user, p, "checkin"));
    }

    @Test
    void travellerCannotAccessOperatorAndLogoutInvalidatesCookie() throws Exception {
        String json =
            "{\"email\":\"test-" +
            UUID.randomUUID() +
            "@example.test\",\"name\":\"Test Customer\",\"password\":\"Synthetic12345\"}";
        var session = mvc
            .perform(
                post("/api/v1/register").header("X-Aero", "1").contentType("application/json").content(json)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("CUSTOMER"))
            .andReturn()
            .getResponse()
            .getCookie("AN_SESSION");
        assertNotNull(session);
        assertTrue(session.isHttpOnly());
        mvc.perform(get("/api/v1/ops").cookie(session)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/logout").header("X-Aero", "1").cookie(session)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void thresholdRaisesFareAndOldPriceIsRejected() {
        outbound = flight("CCU", "MAA", 8);
        for (int row = 3; row <= 6; row++) for (char letter = 'A'; letter <= 'F'; letter++) service.hold(
            user,
            request("" + row + letter)
        );
        assertTrue(schedule.get(outbound.id(), false).fare().compareTo(outbound.fare()) > 0);
        assertThrows(Rejection.class, () -> service.hold(user, request("7C")));
    }
}
