package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Baza floty z ładowarkami. */
@Entity
@Table(name = "bases")
@Getter
@Setter
public class BaseLocation {

    /** ID bazy. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nazwa bazy. */
    @Column(nullable = false, unique = true)
    private String name;

    /** Szerokość geograficzna. */
    @Column(nullable = false)
    private Double latitude;

    /** Długość geograficzna. */
    @Column(nullable = false)
    private Double longitude;

    /** Domyślna liczba ładowarek w bazie. */
    public static final int DEFAULT_CHARGER_COUNT = 2;
    /** Domyślna moc ładowarki w kW. */
    public static final double DEFAULT_CHARGER_POWER_KW = 22.0;

    /** Liczba i moc ładowarek w bazie. */
    private Integer chargerCount;

    /** Moc ładowarki w kW. */
    private Double chargerPowerKW;

    /**
     * Zwraca liczbę ładowarek (domyślnie 2).
     *
     * @return liczba ładowarek albo wartość domyślna
     */
    public int effectiveChargerCount() {
        return chargerCount != null && chargerCount >= 0 ? chargerCount : DEFAULT_CHARGER_COUNT;
    }

    /**
     * Zwraca moc ładowarek (domyślnie 22 kW).
     *
     * @return moc ładowarki albo wartość domyślna
     */
    public double effectiveChargerPowerKW() {
        return chargerPowerKW != null && chargerPowerKW > 0 ? chargerPowerKW : DEFAULT_CHARGER_POWER_KW;
    }
}