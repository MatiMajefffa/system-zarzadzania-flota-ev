package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/** Zadanie podłączenia pojazdu do ładowarki w bazie. */
@Entity
@Table(name = "charging_tasks")
@Getter
@Setter
public class ChargingTask {

    /** Status: zadanie zlecone. */
    public static final String STATUS_ASSIGNED = "ZLECONE";
    /** Status: zadanie wykonane. */
    public static final String STATUS_DONE = "WYKONANE";
    /** Status: zadanie anulowane. */
    public static final String STATUS_CANCELLED = "ANULOWANE";
    /** Statusy zadań w toku. */
    public static final List<String> ACTIVE_STATUSES = List.of(STATUS_ASSIGNED);

    /** ID zadania. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ID pojazdu. */
    @Column(nullable = false)
    private Long vehicleId;

    /** Numer rejestracyjny pojazdu. */
    private String vehicleRegistration;

    /** Baza pojazdu. */
    private String baseName;

    /** Kierowca, który podłącza pojazd. */
    @Column(nullable = false)
    private String employeeId;

    /** Status zadania. */
    @Column(nullable = false)
    private String status = STATUS_ASSIGNED;

    /** Data zlecenia. */
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Data wykonania. */
    private LocalDateTime completedAt;
}
