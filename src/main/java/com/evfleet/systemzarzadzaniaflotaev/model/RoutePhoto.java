package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "route_photos", uniqueConstraints = @UniqueConstraint(columnNames = {"route_id", "type"}))
@Getter
@Setter
public class RoutePhoto {

    public static final String TYPE_PICKUP = "ODBIOR";
    public static final String TYPE_DROPOFF = "ZWROT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "route_id", nullable = false)
    private Long routeId;

    // Odbiór albo zwrot pojazdu
    @Column(nullable = false)
    private String type;

    private String contentType;

    // Plik zdjęcia
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] data;

    private LocalDateTime createdAt = LocalDateTime.now();
}
