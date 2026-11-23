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
    // Puste dla tras zapisanych przed dodaniem tych pól
    private Double chargingPowerKW;
    private Double arrivalSocPercent;
    private Double targetSocPercent;
    // Cena za kWh na stacji w chwili planowania i koszt energii pobranej na postoju [zł]
    private Double pricePerKWh;
    private Double costPln;
}
