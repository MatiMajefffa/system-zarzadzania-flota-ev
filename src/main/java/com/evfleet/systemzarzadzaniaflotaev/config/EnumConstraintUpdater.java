package com.evfleet.systemzarzadzaniaflotaev.config;

import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Hibernate tworzy dla kolumn typu enum ograniczenie CHECK z listą wartości, ale przy ddl-auto=update
 * nie aktualizuje go po dodaniu nowej wartości. Ten krok odtwarza ograniczenie statusu pojazdu
 * z aktualnej listy, zanim seeder i reszta aplikacji zaczną zapisywać pojazdy.
 */
@Component
@Order(0)
@RequiredArgsConstructor
public class EnumConstraintUpdater implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        String allowed = Arrays.stream(VehicleStatus.values())
                .map(status -> "'" + status.name() + "'")
                .collect(Collectors.joining(", "));
        jdbcTemplate.execute("ALTER TABLE vehicles DROP CONSTRAINT IF EXISTS vehicles_status_check");
        jdbcTemplate.execute("ALTER TABLE vehicles ADD CONSTRAINT vehicles_status_check CHECK (status IN (" + allowed + "))");
    }
}
