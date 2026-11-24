package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Zdjęcie kierowcy z odbioru albo zwrotu pojazdu. */
@Entity
@Table(name = "route_photos", uniqueConstraints = @UniqueConstraint(columnNames = {"route_id", "type"}))
@Getter
@Setter
public class RoutePhoto {

    /** Typ: odbiór pojazdu. */
    public static final String TYPE_PICKUP = "ODBIOR";
    /** Typ: zwrot pojazdu. */
    public static final String TYPE_DROPOFF = "ZWROT";

    /** ID zdjęcia. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ID trasy. */
    @Column(name = "route_id", nullable = false)
    private Long routeId;

    /** Odbiór albo zwrot pojazdu. */
    @Column(nullable = false)
    private String type;

    /** Typ pliku. */
    private String contentType;

    /** Plik zdjęcia. */
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] data;

    /** Data wykonania zdjęcia. */
    private LocalDateTime createdAt = LocalDateTime.now();
}
