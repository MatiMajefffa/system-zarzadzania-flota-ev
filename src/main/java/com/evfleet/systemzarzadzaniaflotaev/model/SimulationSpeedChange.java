package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Zmiana przyspieszenia symulacji przejazdów. Historia zmian pozwala przeliczyć czas rzeczywisty
 * na czas symulacji także dla tras rozpoczętych przed zmianą, więc pozycje pojazdów nie przeskakują.
 */
@Entity
@Table(name = "simulation_speed_changes")
@Getter
@Setter
@NoArgsConstructor
public class SimulationSpeedChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Od tej chwili obowiązuje podane przyspieszenie
    @Column(nullable = false)
    private LocalDateTime changedAt;

    // Ile razy symulacja biegnie szybciej niż czas rzeczywisty
    @Column(nullable = false)
    private Double speed;

    public SimulationSpeedChange(LocalDateTime changedAt, double speed) {
        this.changedAt = changedAt;
        this.speed = speed;
    }
}
