package com.evfleet.systemzarzadzaniaflotaev.service;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Parametry kosztu trasy [zł]. */
@Component
@Getter
public class RouteCostModel {

    /** Prędkość zjazdu do stacji. */
    private static final double DETOUR_SPEED_KMH = 40.0;

    /** Cena energii w bazie za kWh. */
    private final double depotEnergyPrice;
    /** Domyślna cena na stacji publicznej za kWh. */
    private final double defaultPublicEnergyPrice;
    /** Koszt minuty pracy kierowcy. */
    private final double driverCostPerMinute;
    /** Próg niskiego stanu baterii w %. */
    private final double lowSocThresholdPercent;
    /** Kara za każdy brakujący punkt procentowy. */
    private final double lowSocPenaltyPerPercent;

    /**
     * Wczytuje parametry kosztu z konfiguracji.
     *
     * @param depotEnergyPrice cena energii w bazie za kWh
     * @param defaultPublicEnergyPrice domyślna cena na stacji publicznej za kWh
     * @param driverCostPerHour koszt godziny pracy kierowcy
     * @param lowSocThresholdPercent próg niskiego stanu baterii w %
     * @param lowSocPenaltyPerPercent kara za brakujący punkt procentowy
     */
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

    /**
     * Zwraca cenę stacji albo cenę domyślną.
     *
     * @param stationPricePerKWh cena stacji za kWh albo null
     * @return cena za kWh
     */
    public double publicPrice(Double stationPricePerKWh) {
        return stationPricePerKWh != null && stationPricePerKWh > 0 ? stationPricePerKWh : defaultPublicEnergyPrice;
    }

    /**
     * Zwraca czas zjazdu do stacji i powrotu na trasę.
     *
     * @param offsetKm odległość stacji od trasy w km
     * @return czas zjazdu i powrotu w minutach
     */
    public double detourMinutes(double offsetKm) {
        return 2 * offsetKm / DETOUR_SPEED_KMH * 60;
    }

    /**
     * Zwraca koszt czasu kierowcy.
     *
     * @param minutes czas w minutach
     * @return koszt w zł
     */
    public double timeCost(double minutes) {
        return minutes * driverCostPerMinute;
    }

    /**
     * Zwraca karę za powrót z niską baterią.
     *
     * @param finalSocPercent stan baterii na końcu w %
     * @return kara w zł
     */
    public double lowSocPenalty(double finalSocPercent) {
        return Math.max(0, lowSocThresholdPercent - finalSocPercent) * lowSocPenaltyPerPercent;
    }
}
