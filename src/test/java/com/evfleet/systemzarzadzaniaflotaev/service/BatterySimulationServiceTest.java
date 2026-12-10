package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Testy jednostkowe modelu zużycia i ładowania baterii. */
@DisplayName("BatterySimulationService – zużycie energii i ładowanie")
class BatterySimulationServiceTest {

    /** Serwis bez repozytorium i zdarzeń (testowane metody ich nie używają). */
    private final BatterySimulationService service = new BatterySimulationService(null, null);

    /**
     * Tworzy pojazd testowy.
     *
     * @param type typ pojazdu
     * @param capacityKWh pojemność baterii
     * @param soc stan naładowania [%]
     * @return pojazd
     */
    private static Vehicle vehicle(VehicleType type, double capacityKWh, int soc) {
        Vehicle vehicle = new Vehicle();
        vehicle.setVehicleType(type);
        vehicle.setBatteryCapacityKWh(capacityKWh);
        vehicle.setStateOfCharge(soc);
        return vehicle;
    }

    /** Sprawdza średnie zużycie dla każdego typu pojazdu. */
    @Test
    @DisplayName("T-BAT-01: zużycie bazowe zależy od typu pojazdu")
    void baseConsumptionPerType() {
        assertThat(service.getBaseConsumption(VehicleType.OSOBOWY)).isEqualTo(0.18);
        assertThat(service.getBaseConsumption(VehicleType.MALY_DOSTAWCZAK)).isEqualTo(0.22);
        assertThat(service.getBaseConsumption(VehicleType.DUZY_DOSTAWCZAK)).isEqualTo(0.30);
        assertThat(service.getBaseConsumption((VehicleType) null)).isEqualTo(0.18);
    }

    /** Sprawdza, że zużycie podane dla pojazdu ma pierwszeństwo przed średnią typu. */
    @Test
    @DisplayName("T-BAT-02: zużycie z danych pojazdu ma pierwszeństwo")
    void vehicleConsumptionOverridesType() {
        Vehicle vehicle = vehicle(VehicleType.DUZY_DOSTAWCZAK, 77, 100);
        vehicle.setConsumptionKWhPerKm(0.27);
        assertThat(service.getBaseConsumption(vehicle)).isEqualTo(0.27);
    }

    /**
     * Sprawdza mnożnik zużycia dla zakresów temperatury.
     *
     * @param temperature temperatura [°C]
     * @param factor oczekiwany mnożnik
     */
    @ParameterizedTest(name = "T-BAT-03.{index}: temperatura {0} °C → mnożnik ×{1}", quoteTextArguments = false)
    @CsvSource({"-20, 1.60", "-10, 1.45", "0, 1.25", "7, 1.10", "20, 1.00", "32, 1.10", "40, 1.20"})
    @DisplayName("T-BAT-03: mnożnik zużycia zależny od temperatury")
    void temperatureFactor(double temperature, double factor) {
        assertThat(service.getTemperatureFactor(temperature)).isEqualTo(factor);
    }

    /** Sprawdza, że zimą zużycie jest wyższe niż latem. */
    @Test
    @DisplayName("T-BAT-04: zużycie przy -10 °C jest większe niż przy 20 °C")
    void winterConsumptionIsHigher() {
        Vehicle vehicle = vehicle(VehicleType.OSOBOWY, 60, 100);
        assertThat(service.getConsumption(vehicle, -10)).isGreaterThan(service.getConsumption(vehicle, 20));
        assertThat(service.getConsumption(vehicle, -10)).isCloseTo(0.18 * 1.45, within(1e-9));
    }

    /**
     * Sprawdza mnożnik zużycia zależny od prędkości.
     *
     * @param speed prędkość [km/h]
     * @param factor oczekiwany mnożnik
     */
    @ParameterizedTest(name = "T-BAT-05.{index}: prędkość {0} km/h → mnożnik ×{1}", quoteTextArguments = false)
    @CsvSource({"40, 0.92", "70, 0.96", "90, 1.00", "130, 1.36", "200, 1.60"})
    @DisplayName("T-BAT-05: mnożnik zużycia zależny od prędkości (maks. ×1,6)")
    void speedFactor(double speed, double factor) {
        assertThat(BatterySimulationService.getSpeedFactor(speed)).isCloseTo(factor, within(1e-9));
    }

    /** Sprawdza czas ładowania poniżej 80% (pełna moc, sprawność 90%). */
    @Test
    @DisplayName("T-BAT-06: ładowanie 20→60 kWh przy 50 kW trwa ≈ 53,3 min")
    void chargingBelowTaper() {
        double minutes = BatterySimulationService.chargingMinutes(20, 60, 100, 50);
        assertThat(minutes).isCloseTo(40 / (50 * 0.9) * 60, within(1e-6));
    }

    /** Sprawdza, że ładowanie powyżej 80% trwa dwa razy dłużej. */
    @Test
    @DisplayName("T-BAT-07: 20 kWh powyżej 80% ładuje się 2× dłużej niż poniżej")
    void chargingAboveTaperIsSlower() {
        double below = BatterySimulationService.chargingMinutes(40, 60, 100, 50);
        double above = BatterySimulationService.chargingMinutes(80, 100, 100, 50);
        assertThat(above).isCloseTo(2 * below, within(1e-6));
    }

    /** Sprawdza ładowanie przechodzące przez próg 80%. */
    @Test
    @DisplayName("T-BAT-08: ładowanie 70→90% = część szybka + część wolna")
    void chargingAcrossTaper() {
        double minutes = BatterySimulationService.chargingMinutes(70, 90, 100, 50);
        double expected = (10 / (50 * 0.9) + 10 / (50 * 0.5 * 0.9)) * 60;
        assertThat(minutes).isCloseTo(expected, within(1e-6));
    }

    /** Sprawdza, że moc ładowania to mniejsza z mocy stacji i pojazdu. */
    @Test
    @DisplayName("T-BAT-09: moc ładowania = min(moc stacji, moc pojazdu)")
    void effectiveChargingPower() {
        assertThat(BatterySimulationService.getEffectiveChargingPowerKW(50.0, 150)).isEqualTo(50.0);
        assertThat(BatterySimulationService.getEffectiveChargingPowerKW(300.0, 150)).isEqualTo(150.0);
    }

    /** Sprawdza moc domyślną 22 kW, gdy stacja nie podaje mocy. */
    @Test
    @DisplayName("T-BAT-10: brak mocy stacji → 22 kW")
    void missingStationPowerUsesDefault() {
        assertThat(BatterySimulationService.getEffectiveChargingPowerKW(null, 150)).isEqualTo(22.0);
        assertThat(BatterySimulationService.getEffectiveChargingPowerKW(0.0, 150)).isEqualTo(22.0);
    }

    /** Sprawdza maksymalną moc ładowania z danych pojazdu albo domyślną dla typu. */
    @Test
    @DisplayName("T-BAT-11: maks. moc ładowania pojazdu albo wartość domyślna typu")
    void maxChargingPower() {
        Vehicle own = vehicle(VehicleType.OSOBOWY, 60, 100);
        own.setMaxChargingPowerKW(235.0);
        assertThat(BatterySimulationService.getMaxChargingPowerKW(own)).isEqualTo(235.0);
        assertThat(BatterySimulationService.getMaxChargingPowerKW(vehicle(VehicleType.MALY_DOSTAWCZAK, 50, 100))).isEqualTo(80.0);
        assertThat(BatterySimulationService.getMaxChargingPowerKW(vehicle(VehicleType.DUZY_DOSTAWCZAK, 77, 100))).isEqualTo(110.0);
    }

    /** Sprawdza rozliczenie przejazdu: spadek baterii i wzrost przebiegu. */
    @Test
    @DisplayName("T-BAT-12: 100 km przy 0,2 kWh/km zużywa 40% baterii 50 kWh")
    void applyDriveReducesBattery() {
        Vehicle vehicle = vehicle(VehicleType.OSOBOWY, 50, 80);
        vehicle.setConsumptionKWhPerKm(0.2);
        service.applyDrive(vehicle, 100.0, 20, 0);
        assertThat(vehicle.getStateOfCharge()).isEqualTo(40);
        assertThat(vehicle.getTotalMileage()).isEqualTo(100.0);
    }

    /** Sprawdza, że energia doładowana w trasie zwiększa stan baterii. */
    @Test
    @DisplayName("T-BAT-13: doładowanie w trasie jest doliczane do baterii")
    void applyDriveWithCharging() {
        Vehicle vehicle = vehicle(VehicleType.OSOBOWY, 50, 80);
        vehicle.setConsumptionKWhPerKm(0.2);
        service.applyDrive(vehicle, 100.0, 20, 10);
        assertThat(vehicle.getStateOfCharge()).isEqualTo(60);
    }

    /** Sprawdza, że stan baterii nie spada poniżej 0%. */
    @Test
    @DisplayName("T-BAT-14: stan baterii nie spada poniżej 0%")
    void stateOfChargeNeverNegative() {
        Vehicle vehicle = vehicle(VehicleType.OSOBOWY, 50, 30);
        vehicle.setConsumptionKWhPerKm(0.2);
        service.applyDrive(vehicle, 1000.0, 20, 0);
        assertThat(vehicle.getStateOfCharge()).isZero();
    }

    /** Sprawdza, że brak dystansu nie zmienia pojazdu. */
    @Test
    @DisplayName("T-BAT-15: brak dystansu → pojazd bez zmian")
    void applyDriveWithoutDistance() {
        Vehicle vehicle = vehicle(VehicleType.OSOBOWY, 50, 80);
        service.applyDrive(vehicle, null, 20, 0);
        assertThat(vehicle.getStateOfCharge()).isEqualTo(80);
        assertThat(vehicle.getTotalMileage()).isEqualTo(0.0);
    }

    /** Sprawdza ustawienie baterii według energii z osi czasu symulacji. */
    @Test
    @DisplayName("T-BAT-16: 25 kWh z 50 kWh po symulacji → SoC 50%")
    void applySimulatedDrive() {
        Vehicle vehicle = vehicle(VehicleType.OSOBOWY, 50, 100);
        service.applySimulatedDrive(vehicle, 25, 120);
        assertThat(vehicle.getStateOfCharge()).isEqualTo(50);
        assertThat(vehicle.getTotalMileage()).isEqualTo(120.0);
    }
}
