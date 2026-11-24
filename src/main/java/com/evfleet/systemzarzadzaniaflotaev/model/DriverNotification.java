package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Powiadomienie dla kierowcy. */
@Entity
@Table(name = "driver_notifications")
@Getter
@Setter
public class DriverNotification {

    /** ID powiadomienia. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Kierowca, do którego trafia powiadomienie. */
    @Column(nullable = false)
    private String employeeId;

    /** Trasa, której dotyczy powiadomienie. */
    private Long routeId;

    /** Treść powiadomienia. */
    @Column(nullable = false, length = 1000)
    private String description;

    /** Typ powiadomienia. */
    private String type = "ZLECENIE_TRASY";
    /** Numer rejestracyjny pojazdu. */
    private String vehicleRegistration;
    /** NIEODCZYTANY albo ODCZYTANY. */
    private String status = "NIEODCZYTANY";
    /** Data utworzenia. */
    private LocalDateTime createdAt = LocalDateTime.now();
}