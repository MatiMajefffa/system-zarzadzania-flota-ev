package com.evfleet.systemzarzadzaniaflotaev.model;

import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Pojazd elektryczny floty. */
@Entity
@Table(name = "vehicles")
@Getter
@Setter
public class Vehicle {

    /** ID pojazdu. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Numer rejestracyjny. */
    @Column(nullable = false, unique = true)
    private String registrationNumber;

    /** Model. */
    @Column(nullable = false)
    private String model;

    /** Pojemność baterii w kWh. */
    @Column(nullable = false)
    private Double batteryCapacityKWh;

    /** Stan naładowania w %. */
    @Column(nullable = false)
    private Integer stateOfCharge;

    /** Typ pojazdu. */
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type")
    private VehicleType vehicleType;

    /** Status pojazdu. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleStatus status;


    /** Blokada przez menedżera. */
    @Column(name = "is_blocked")
    private Boolean isBlocked = false;

    /** Przebieg [km]. */
    @Column(name = "total_mileage")
    private Double totalMileage = 0.0;

    /** Baza pojazdu. */
    @Column(name = "current_base")
    private String currentBase = "Baza Katowice";

    /** Stan baterii na początku ładowania w %. */
    private Integer chargingStartSoc;
    /** Początek ładowania w bazie. */
    private LocalDateTime chargingStartedAt;
    /** Planowany koniec ładowania. */
    private LocalDateTime chargingEndsAt;

    /** Maksymalna moc ładowania [kW]. */
    private Double maxChargingPowerKW;

    /** Zużycie energii [kWh/km]. */
    private Double consumptionKWhPerKm;

    /** Od kiedy pojazd czeka na ładowarkę. */
    private LocalDateTime chargingQueuedAt;
}