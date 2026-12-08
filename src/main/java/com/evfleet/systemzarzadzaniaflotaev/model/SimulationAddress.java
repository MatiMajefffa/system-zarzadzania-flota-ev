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

/** Adres docelowy zleceń w symulacji floty (znaleziony przez wyszukiwarkę adresów). */
@Entity
@Table(name = "simulation_addresses")
@Getter
@Setter
@NoArgsConstructor
public class SimulationAddress {

    /** ID adresu. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Adres w postaci tekstu. */
    @Column(nullable = false)
    private String label;

    /** Szerokość geograficzna. */
    @Column(nullable = false)
    private Double latitude;

    /** Długość geograficzna. */
    @Column(nullable = false)
    private Double longitude;

    /** Data dodania. */
    private LocalDateTime createdAt = LocalDateTime.now();

    /**
     * Tworzy adres.
     *
     * @param label adres w postaci tekstu
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     */
    public SimulationAddress(String label, Double latitude, Double longitude) {
        this.label = label;
        this.latitude = latitude;
        this.longitude = longitude;
    }
}
