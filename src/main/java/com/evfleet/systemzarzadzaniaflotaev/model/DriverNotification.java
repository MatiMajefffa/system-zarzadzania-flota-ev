package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "driver_notifications")
@Getter
@Setter
public class DriverNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Kierowca, do którego trafia powiadomienie
    @Column(nullable = false)
    private String employeeId;

    // Trasa, której dotyczy powiadomienie
    private Long routeId;

    @Column(nullable = false, length = 1000)
    private String description;

    private String type = "ZLECENIE_TRASY";
    private String vehicleRegistration;
    private String status = "NIEODCZYTANY"; // NIEODCZYTANY albo ODCZYTANY
    private LocalDateTime createdAt = LocalDateTime.now();
}