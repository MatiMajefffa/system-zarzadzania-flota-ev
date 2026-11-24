package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Postój na ładowanie na trasie. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class RouteChargingStop {

    /** Nazwa stacji. */
    private String name;
    /** Szerokość geograficzna. */
    private double latitude;
    /** Długość geograficzna. */
    private double longitude;
    /** Doładowana energia w kWh. */
    private double chargeKWh;
    /** Czas ładowania w minutach. */
    private double chargingMinutes;
    /** Moc ładowania i poziom baterii na postoju. */
    private Double chargingPowerKW;
    /** Stan baterii przy dojeździe w %. */
    private Double arrivalSocPercent;
    /** Stan baterii po ładowaniu w %. */
    private Double targetSocPercent;
    /** Cena za kWh i koszt postoju. */
    private Double pricePerKWh;
    /** Koszt ładowania w zł. */
    private Double costPln;
}
