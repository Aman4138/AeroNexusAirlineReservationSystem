package com.aeronexus;

import com.google.zxing.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class BookingApi {

    private final Accounts accounts;
    private final Reservations reservations;

    BookingApi(Accounts accounts, Reservations reservations) {
        this.accounts = accounts;
        this.reservations = reservations;
    }

    @GetMapping("/bookings")
    List<Map<String, Object>> bookings(HttpServletRequest req) {
        var u = accounts.user(req);
        return reservations
            .list(u)
            .stream()
            .map(p -> reservations.detail(u, p))
            .toList();
    }

    @PostMapping("/bookings")
    Map<String, Object> book(@RequestBody Reservations.Request input, HttpServletRequest req) {
        var u = accounts.user(req);
        return reservations.detail(u, reservations.hold(u, input));
    }

    @GetMapping("/bookings/{pnr}")
    Map<String, Object> show(@PathVariable String pnr, HttpServletRequest req) {
        return reservations.detail(accounts.user(req), pnr);
    }

    @PostMapping("/bookings/{pnr}/{action}")
    Map<String, Object> change(
        @PathVariable String pnr,
        @PathVariable String action,
        HttpServletRequest req
    ) {
        var u = accounts.user(req);
        reservations.change(u, pnr, action);
        return reservations.detail(u, pnr);
    }

    @GetMapping(value = "/bookings/{pnr}/qr/{code}", produces = "image/svg+xml")
    String qr(
        @PathVariable String pnr,
        @PathVariable String code,
        HttpServletRequest req
    ) throws WriterException {
        var b = show(pnr, req);
        boolean valid =
            "CONFIRMED".equals(b.get("state")) &&
            ((List<?>) b.get("tickets"))
                .stream()
                .anyMatch(
                    t ->
                        code.equals(((Map<?, ?>) t).get("code")) &&
                        Boolean.TRUE.equals(((Map<?, ?>) t).get("checked_in"))
                );
        if (!valid) throw new Rejection(404, "Pass unavailable.");
        var bits = new MultiFormatWriter().encode("AERONEXUS:DEMO:" + code, BarcodeFormat.QR_CODE, 128, 128);
        var svg = new StringBuilder(
            "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 128 128'><path d='"
        );
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) if (bits.get(x, y)) svg.append("M")
            .append(x)
            .append(' ')
            .append(y)
            .append("h1v1h-1Z");
        return svg.append("'/></svg>").toString();
    }

    @GetMapping("/ops")
    Map<String, Object> ops(HttpServletRequest req) {
        accounts.admin(req);
        return reservations.metrics();
    }

    @PostMapping("/ops/{flight}/{action}")
    void update(@PathVariable String flight, @PathVariable String action, HttpServletRequest req) {
        reservations.operate(accounts.admin(req), flight, action);
    }
}
