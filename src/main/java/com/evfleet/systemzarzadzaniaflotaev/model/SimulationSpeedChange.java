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

/** Zmiana przyspieszenia symulacji. */
@Entity
@Table(name = "simulation_speed_changes")
@Getter
@Setter
@NoArgsConstructor
public class SimulationSpeedChange {

    /** ID zmiany. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Chwila zmiany. */
    @Column(nullable = false)
    private LocalDateTime changedAt;

    /** Przyspieszenie symulacji. */
    @Column(nullable = false)
    private Double speed;

    /**
     * Tworzy zmianę przyspieszenia.
     *
     * @param changedAt czas zmiany
     * @param speed nowa prędkość symulacji
     */
    public SimulationSpeedChange(LocalDateTime changedAt, double speed) {
        this.changedAt = changedAt;
        this.speed = speed;
    }
}
