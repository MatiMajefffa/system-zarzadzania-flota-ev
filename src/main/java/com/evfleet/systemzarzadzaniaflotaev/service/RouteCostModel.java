package com.evfleet.systemzarzadzaniaflotaev.service;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Parametry kosztu trasy [zł]
@Component
@Getter
public class RouteCostModel {

    // Prędkość zjazdu do stacji
    private static final double DETOUR_SPEED_KMH = 40.0;

    private final double depotEnergyPrice;
    private final double defaultPublicEnergyPrice;
    private final double driverCostPerMinute;
    private final double lowSocThresholdPercent;
    private final double lowSocPenaltyPerPercent;

    // Wczytuje parametry kosztu z konfiguracji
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

    // Zwraca cenę stacji albo cenę domyślną
    public double publicPrice(Double stationPricePerKWh) {
        return stationPricePerKWh != null && stationPricePerKWh > 0 ? stationPricePerKWh : defaultPublicEnergyPrice;
    }

    // Zwraca czas zjazdu do stacji i powrotu na trasę
    public double detourMinutes(double offsetKm) {
        return 2 * offsetKm / DETOUR_SPEED_KMH * 60;
    }

    // Zwraca koszt czasu kierowcy
    public double timeCost(double minutes) {
        return minutes * driverCostPerMinute;
    }

    // Zwraca karę za powrót z niską baterią
    public double lowSocPenalty(double finalSocPercent) {
        return Math.max(0, lowSocThresholdPercent - finalSocPercent) * lowSocPenaltyPerPercent;
    }
}
