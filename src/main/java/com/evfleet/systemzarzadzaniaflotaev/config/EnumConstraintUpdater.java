package com.evfleet.systemzarzadzaniaflotaev.config;

import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Odświeża ograniczenie CHECK statusu pojazdu przy starcie. */
@Component
@Order(0)
@RequiredArgsConstructor
public class EnumConstraintUpdater implements CommandLineRunner {

    /** Dostęp do bazy przez JDBC. */
    private final JdbcTemplate jdbcTemplate;

    /**
     * Odtwarza listę dozwolonych statusów pojazdu w bazie danych.
     *
     * @param args argumenty startowe
     */
    @Override
    public void run(String... args) {
        String allowed = Arrays.stream(VehicleStatus.values())
                .map(status -> "'" + status.name() + "'")
                .collect(Collectors.joining(", "));
        jdbcTemplate.execute("ALTER TABLE vehicles DROP CONSTRAINT IF EXISTS vehicles_status_check");
        jdbcTemplate.execute("ALTER TABLE vehicles ADD CONSTRAINT vehicles_status_check CHECK (status IN (" + allowed + "))");
    }
}
