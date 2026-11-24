package com.evfleet.systemzarzadzaniaflotaev.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Trasa zlecona kierowcy. */
@Entity
@Table(name = "assigned_routes")
@Getter
@Setter
public class RouteEntity {

    /** Status: zlecona. */
    public static final String STATUS_ASSIGNED = "ZLECONA";
    /** Status: w trakcie. */
    public static final String STATUS_IN_PROGRESS = "W_TRAKCIE";
    /** Status: zakończona. */
    public static final String STATUS_FINISHED = "ZAKONCZONA";
    /** Status: anulowana. */
    public static final String STATUS_CANCELLED = "ANULOWANA";
    /** Statusy trasy w toku. */
    public static final List<String> ACTIVE_STATUSES = List.of(STATUS_ASSIGNED, STATUS_IN_PROGRESS);

    /** ID trasy. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ID kierowcy. */
    private String employeeId;
    /** ID pojazdu. */
    private Long vehicleId;
    /** Numer rejestracyjny pojazdu. */
    private String vehicleRegistrationNumber;

    /** Adres startowy. */
    private String startAddress;
    /** Adres docelowy. */
    private String endAddress;
    /** Dystans w km. */
    private Double distanceKm;
    /** Potrzebna energia w kWh. */
    private Double energyRequiredKWh;
    /** Zasięg pojazdu w km. */
    private Double vehicleRangeKm;
    /** Nazwa bazy powrotu. */
    private String returnBaseName;

    /** Współrzędne startu i celu. */
    private Double startLat;
    /** Długość geograficzna startu. */
    private Double startLng;
    /** Szerokość geograficzna celu. */
    private Double endLat;
    /** Długość geograficzna celu. */
    private Double endLng;

    /** Postoje na ładowanie. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "route_charging_stops", joinColumns = @JoinColumn(name = "route_id"))
    @OrderColumn(name = "stop_order")
    private List<RouteChargingStop> chargingStops = new ArrayList<>();

    /** Koszt planowany. */
    @Embedded
    private PlannedRouteCost plannedCost;

    /** Status trasy. */
    private String status = STATUS_ASSIGNED;
    /** Data zlecenia. */
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Przebieg trasy i czas jazdy. */
    @JsonIgnore
    @Column(columnDefinition = "text")
    private String pathGeometry;
    /** Planowany czas jazdy w sekundach. */
    private Double plannedDurationSeconds;

    /** Oś czasu symulacji przejazdu. */
    @JsonIgnore
    @Column(columnDefinition = "text")
    private String timeline;

    /** Odbiór pojazdu. */
    private LocalDateTime startedAt;
    /** Dojazd do celu. */
    private LocalDateTime arrivedAt;

    /**
     * Zwraca czas jazdy do celu w minutach.
     *
     * @return czas jazdy w minutach albo null
     */
    @JsonIgnore
    public Long getDrivingMinutes() {
        return startedAt == null || arrivedAt == null ? null : Duration.between(startedAt, arrivedAt).toMinutes();
    }
}