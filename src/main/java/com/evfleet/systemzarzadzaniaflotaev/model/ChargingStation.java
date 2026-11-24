package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/** Publiczna stacja ładowania. */
@Entity
@Table(name = "charging_stations")
@Getter
@Setter
public class ChargingStation {

    /** Przedrostek ID stacji z EIPA. */
    public static final String EIPA_PREFIX = "EIPA-";
    /** Przedrostek ID stacji z OpenChargeMap. */
    public static final String OCM_PREFIX = "OCM-";

    /** ID stacji. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nazwa stacji. */
    @Column(nullable = false)
    private String name;

    /** Moc ładowania w kW. */
    @Column(nullable = false)
    private Double powerKW;

    /** Czy stacja jest dostępna. */
    @Column(nullable = false)
    private Boolean isAvailable;

    /** Położenie stacji. */
    @Column(columnDefinition = "geometry(Point, 4326)", nullable = false)
    private Point location;

    /** Identyfikator stacji w EIPA albo OCM. */
    @Column(unique = true)
    private String externalId;

    /** Status stacji. */
    @Enumerated(EnumType.STRING)
    private StationStatus status;

    /** Liczba wolnych punktów. */
    private Integer freePoints;

    /** Liczba wszystkich punktów. */
    private Integer totalPoints;

    /** Czas ostatniej zmiany statusu. */
    private LocalDateTime statusUpdatedAt;

    /** Cena za kWh. */
    private Double pricePerKWh;

    /** Punkty ładowania EIPA tej stacji. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "charging_station_points", joinColumns = @JoinColumn(name = "station_id"))
    @Column(name = "eipa_point_id")
    private Set<Long> eipaPointIds = new HashSet<>();

    /**
     * Ustawia status stacji i liczbę wolnych punktów.
     *
     * @param newStatus nowy status
     * @param free liczba wolnych punktów
     * @param total liczba wszystkich punktów
     * @param updatedAt czas aktualizacji
     */
    public void applyStatus(StationStatus newStatus, Integer free, Integer total, LocalDateTime updatedAt) {
        this.status = newStatus;
        this.freePoints = free;
        this.totalPoints = total;
        this.statusUpdatedAt = updatedAt;
        this.isAvailable = newStatus.allowsCharging();
    }
}
