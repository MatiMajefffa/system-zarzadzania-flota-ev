package com.evfleet.systemzarzadzaniaflotaev.service;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Parametry kosztu trasy używane do wyboru stacji ładowania i najtańszego pojazdu.
 * Wszystkie kwoty w złotych, wartości do zmiany w application.properties.
 */
@Component
@Getter
public class RouteCostModel {

    // Prędkość, z jaką liczony jest zjazd z trasy do stacji i z powrotem
    private static final double DETOUR_SPEED_KMH = 40.0;

    private final double depotEnergyPrice;
    private final double defaultPublicEnergyPrice;
    private final double driverCostPerMinute;
    private final double lowSocThresholdPercent;
    private final double lowSocPenaltyPerPercent;

    public RouteCostModel(@Value("${application.costs.depot-energy-price}") double depotEnergyPrice,
                          @Value("${application.costs.public-energy-price}") double defaultPublicEnergyPrice,
                          @Value("${application.costs.driver-cost-per-hour}") double driverCostPerHour,
                          @Value("${application.costs.low-soc-threshold-percent}") double lowSocThresholdPercent,
                          @Value("${application.costs.low-soc-penalty-per-percent}") double lowSocPenaltyPerPercent) {
        this.depotEnergyPrice = depotEnergyPrice;
        this.defaultPublicEnergyPrice = defaultPublicEnergyPrice;
        this.driverCostPerMinute = driverCostPerHour / 60.0;
        this.lowSocThresholdPercent = lowSocThresholdPercent;
        this.lowSocPenaltyPerPercent = lowSocPenaltyPerPercent;
    }

    // Cena na stacji z EIPA albo średnia rynkowa, gdy stacja jej nie podaje
    public double publicPrice(Double stationPricePerKWh) {
        return stationPricePerKWh != null && stationPricePerKWh > 0 ? stationPricePerKWh : defaultPublicEnergyPrice;
    }

    // Szacowany czas zjazdu do stacji oddalonej od trasy o offsetKm (tam i z powrotem)
    public double detourMinutes(double offsetKm) {
        return 2 * offsetKm / DETOUR_SPEED_KMH * 60;
    }

    public double timeCost(double minutes) {
        return minutes * driverCostPerMinute;
    }

    // Kara za powrót z baterią poniżej progu: pojazd będzie dłużej niedostępny przez ładowanie w bazie
    public double lowSocPenalty(double finalSocPercent) {
        return Math.max(0, lowSocThresholdPercent - finalSocPercent) * lowSocPenaltyPerPercent;
    }
}
