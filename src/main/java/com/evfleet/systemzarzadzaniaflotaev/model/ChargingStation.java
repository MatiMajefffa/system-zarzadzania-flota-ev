package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "charging_stations")
@Getter
@Setter
public class ChargingStation {

    public static final String EIPA_PREFIX = "EIPA-";
    public static final String OCM_PREFIX = "OCM-";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Double powerKW;

    @Column(nullable = false)
    private Boolean isAvailable;

    @Column(columnDefinition = "geometry(Point, 4326)", nullable = false)
    private Point location;

    // Identyfikator w źródle danych, np. EIPA-240 (baza z EIPA) albo OCM-12345; null dla stacji testowych
    @Column(unique = true)
    private String externalId;

    @Enumerated(EnumType.STRING)
    private StationStatus status;

    private Integer freePoints;

    private Integer totalPoints;

    private LocalDateTime statusUpdatedAt;

    // Typowa cena za kWh na stacji (mediana cen punktów z EIPA); brak = cena nieznana
    private Double pricePerKWh;

    // Identyfikatory punktów ładowania EIPA tej lokalizacji, potrzebne do dopasowania danych dynamicznych
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "charging_station_points", joinColumns = @JoinColumn(name = "station_id"))
    @Column(name = "eipa_point_id")
    private Set<Long> eipaPointIds = new HashSet<>();

    public void applyStatus(StationStatus newStatus, Integer free, Integer total, LocalDateTime updatedAt) {
        this.status = newStatus;
        this.freePoints = free;
        this.totalPoints = total;
        this.statusUpdatedAt = updatedAt;
        this.isAvailable = newStatus.allowsCharging();
    }
}
