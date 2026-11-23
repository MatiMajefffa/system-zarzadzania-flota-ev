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

/**
 * Zadanie dla kierowcy: podstawić pojazd z kolejki pod zwolnioną ładowarkę w bazie i podłączyć go.
 */
@Entity
@Table(name = "charging_tasks")
@Getter
@Setter
public class ChargingTask {

    public static final String STATUS_ASSIGNED = "ZLECONE";
    public static final String STATUS_DONE = "WYKONANE";
    public static final String STATUS_CANCELLED = "ANULOWANE";
    public static final List<String> ACTIVE_STATUSES = List.of(STATUS_ASSIGNED);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long vehicleId;

    private String vehicleRegistration;

    // Nazwa bazy, w której stoi pojazd i ładowarka
    private String baseName;

    // Kierowca, który ma podłączyć pojazd
    @Column(nullable = false)
    private String employeeId;

    @Column(nullable = false)
    private String status = STATUS_ASSIGNED;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime completedAt;
}
