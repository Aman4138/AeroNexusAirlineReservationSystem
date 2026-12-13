package com.aeronexus;

import static com.aeronexus.Rejection.*;
import static java.nio.charset.StandardCharsets.UTF_8;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class BrowserHeaders extends OncePerRequestFilter {

    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
        throws ServletException, IOException
    {
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader(
            "Content-Security-Policy",
            "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"
        );
        res.setHeader("Referrer-Policy", "no-referrer");
        if (req.getRequestURI().startsWith("/api/")) res.setHeader("Cache-Control", "no-store");
        if (
            !Set.of("HEAD", "GET").contains(req.getMethod()) &&
            (!"1".equals(req.getHeader("X-Aero")) || "cross-site".equals(req.getHeader("Sec-Fetch-Site")))
        ) {
            res.sendError(403);
            return;
        }
        chain.doFilter(req, res);
    }
}

@RestController
@RequestMapping("/api/v1")
class Accounts {

    record User(long id, String name, String email, String role) {}

    record Credentials(String name, String email, String password) {}

    private final JdbcTemplate db;
    private final Clock clock;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(11);
    private final SecureRandom random = new SecureRandom();

    Accounts(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    private String token() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(UTF_8))
            );
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Bean
    ApplicationRunner seedOperator() {
        return args -> {
            String password = System.getenv("AERO_ADMIN_PASSWORD");
            if (password == null || password.isBlank()) {
                password = token().substring(0, 16);
                System.out.println("Local demo operator   ops@aeronexus.test   Password   " + password);
            }
            require(
                password.length() >= 10 && password.getBytes(UTF_8).length <= 72,
                "Invalid operator password length"
            );
            String email = "ops@aeronexus.test";
            if (
                db.update(
                    "update accounts set digest=? where email=? and privilege='ADMIN'",
                    encoder.encode(password),
                    email
                ) == 0
            ) db.update(
                "insert into accounts(email,display_name,digest,privilege) values(?,?,?,'ADMIN')",
                email,
                "Operations",
                encoder.encode(password)
            );
            db.update(
                "delete from sessions where expires<=? or account_id in (select id from accounts where privilege='ADMIN')",
                now()
            );
        };
    }

    long now() {
        return clock.instant().getEpochSecond();
    }

    private String session(HttpServletRequest request) {
        if (request.getCookies() != null) for (Cookie c : request.getCookies())
            if (c.getName().equals("AN_SESSION")) return hash(c.getValue());
        return "";
    }

    User user(HttpServletRequest request) {
        return db
            .query(
                "select a.* from accounts a join sessions s on s.account_id=a.id where s.digest=? and s.expires>?",
                (rs, i) ->
                    new User(
                        rs.getLong("id"),
                        rs.getString("display_name"),
                        rs.getString("email"),
                        rs.getString("privilege")
                    ),
                session(request),
                now()
            )
            .stream()
            .findFirst()
            .orElseThrow(() -> new Rejection(401, "Please sign in again."));
    }

    User admin(HttpServletRequest request) {
        User u = user(request);
        if (!u.role.equals("ADMIN")) throw new Rejection(403, "Operator access required.");
        return u;
    }

    static String cleanName(String s) {
        require(
            s != null && s.strip().matches("[\\p{L}][\\p{L}\\p{M} .’'-]{1,69}"),
            "Enter a valid full name."
        );
        return s.strip();
    }

    @GetMapping("/me")
    User me(HttpServletRequest req) {
        return user(req);
    }

    private void cookie(HttpServletResponse res, String token, int age, HttpServletRequest req) {
        res.setHeader(
            "Set-Cookie",
            "AN_SESSION=" +
                token +
                "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" +
                age +
                (req.isSecure() ? "; Secure" : "")
        );
    }

    @PostMapping({ "/login", "/register" })
    User login(@RequestBody Credentials c, HttpServletRequest req, HttpServletResponse res) {
        String email = Objects.toString(c.email, "").strip().toLowerCase(Locale.ROOT);
        require(
            email.length() <= 180 && email.matches("[^@\\s]+@[^@\\s]+[.][^@\\s]+"),
            "Check your email address."
        );
        require(
            c.password != null && c.password.length() >= 10 && c.password.getBytes(UTF_8).length <= 72,
            "Use 10–72 bytes for the password."
        );
        if (req.getRequestURI().endsWith("/register")) {
            require(!email.equals("ops@aeronexus.test"), "Reserved email.");
            db.update(
                "insert into accounts(email,display_name,digest,privilege) values(?,?,?,'CUSTOMER')",
                email,
                cleanName(c.name),
                encoder.encode(c.password)
            );
        }
        var rows = db.queryForList("select * from accounts where email=?", email);
        if (
            rows.isEmpty() || !encoder.matches(c.password, (String) rows.getFirst().get("digest"))
        ) throw new Rejection(401, "Incorrect email or password.");
        var row = rows.getFirst();
        User u = new User(
            ((Number) row.get("id")).longValue(),
            (String) row.get("display_name"),
            email,
            (String) row.get("privilege")
        );
        String token = token();
        db.update("delete from sessions where digest=?", session(req));
        db.update("insert into sessions values(?,?,?)", hash(token), u.id, now() + 28800);
        cookie(res, token, 28800, req);
        return u;
    }

    @PostMapping("/logout")
    void logout(HttpServletRequest req, HttpServletResponse res) {
        db.update("delete from sessions where digest=?", session(req));
        cookie(res, "", 0, req);
    }
}
