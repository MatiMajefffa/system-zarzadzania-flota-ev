package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class RouteChargingStop {

    private String name;
    private double latitude;
    private double longitude;
    private double chargeKWh;
    private double chargingMinutes;
    // Moc ładowania i poziom baterii na postoju
    private Double chargingPowerKW;
    private Double arrivalSocPercent;
    private Double targetSocPercent;
    // Cena za kWh i koszt postoju
    private Double pricePerKWh;
    private Double costPln;
}
