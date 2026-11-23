package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "bases")
@Getter
@Setter
public class BaseLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name; // np. "Baza Katowice"

    @Column(nullable = false)
    private Double latitude; // Szerokość geograficzna

    @Column(nullable = false)
    private Double longitude; // Długość geograficzna

    public static final int DEFAULT_CHARGER_COUNT = 2;
    public static final double DEFAULT_CHARGER_POWER_KW = 22.0;

    // Liczba stanowisk ładowania w bazie i ich moc (AC), ustawiane w danych startowych; puste = wartości domyślne
    private Integer chargerCount;

    private Double chargerPowerKW;

    public int effectiveChargerCount() {
        return chargerCount != null && chargerCount >= 0 ? chargerCount : DEFAULT_CHARGER_COUNT;
    }

    public double effectiveChargerPowerKW() {
        return chargerPowerKW != null && chargerPowerKW > 0 ? chargerPowerKW : DEFAULT_CHARGER_POWER_KW;
    }
}