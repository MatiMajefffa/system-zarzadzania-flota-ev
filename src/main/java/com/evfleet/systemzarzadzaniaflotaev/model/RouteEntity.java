package com.evfleet.systemzarzadzaniaflotaev.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "assigned_routes")
@Getter
@Setter
public class RouteEntity {

    public static final String STATUS_ASSIGNED = "ZLECONA";
    public static final String STATUS_IN_PROGRESS = "W_TRAKCIE";
    public static final String STATUS_FINISHED = "ZAKONCZONA";
    public static final String STATUS_CANCELLED = "ANULOWANA";
    // Statusy trasy w toku
    public static final List<String> ACTIVE_STATUSES = List.of(STATUS_ASSIGNED, STATUS_IN_PROGRESS);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String employeeId; // ID kierowcy
    private Long vehicleId; // ID pojazdu
    private String vehicleRegistrationNumber;

    private String startAddress;
    private String endAddress;
    private Double distanceKm;
    private Double energyRequiredKWh;
    private Double vehicleRangeKm;
    private String returnBaseName;

    // Współrzędne startu i celu
    private Double startLat;
    private Double startLng;
    private Double endLat;
    private Double endLng;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "route_charging_stops", joinColumns = @JoinColumn(name = "route_id"))
    @OrderColumn(name = "stop_order")
    private List<RouteChargingStop> chargingStops = new ArrayList<>();

    // Koszt planowany
    @Embedded
    private PlannedRouteCost plannedCost;

    /** Rozliczenie po zakończeniu trasy. */
    @Embedded
    private RouteSettlement settlement;

    private String status = STATUS_ASSIGNED;
    private LocalDateTime createdAt = LocalDateTime.now();

    // Przebieg trasy i czas jazdy
    @JsonIgnore
    @Column(columnDefinition = "text")
    private String pathGeometry;
    private Double plannedDurationSeconds;

    // Oś czasu symulacji przejazdu
    @JsonIgnore
    @Column(columnDefinition = "text")
    private String timeline;

    private LocalDateTime startedAt; // Odbiór pojazdu
    private LocalDateTime arrivedAt; // Dojazd do celu
    private LocalDateTime finishedAt; // Zwrot pojazdu do bazy

    // Zwraca czas jazdy do celu w minutach
    @JsonIgnore
    public Long getDrivingMinutes() {
        return startedAt == null || arrivedAt == null ? null : Duration.between(startedAt, arrivedAt).toMinutes();
    }
}