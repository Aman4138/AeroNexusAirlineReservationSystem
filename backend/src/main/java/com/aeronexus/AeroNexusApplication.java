package com.aeronexus;

import java.time.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.*;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
@RestController
public class AeroNexusApplication {

    public static void main(String[] args) {
        SpringApplication.run(AeroNexusApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @GetMapping("/api/v1/system/status")
    public Map<String, Object> status() {
        return Map.of(
            "success",
            true,
            "message",
            "AeroNexus backend is operational",
            "timestamp",
            Instant.now(),
            "data",
            Map.of("application", "AeroNexus", "version", "1.0.0", "status", "UP")
        );
    }
}
