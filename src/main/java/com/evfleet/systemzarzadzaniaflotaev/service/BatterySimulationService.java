package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.RouteResponseDto;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

/** Symuluje zużycie i ładowanie baterii pojazdów. */
@Service
@RequiredArgsConstructor
public class BatterySimulationService {

    /** Domyślna moc ładowarki w kW. */
    public static final double DEFAULT_CHARGER_POWER_KW = 22.0;
    /** Sprawność ładowania. */
    public static final double CHARGING_EFFICIENCY = 0.9;
    /** Próg stanu baterii do automatycznego ładowania w %. */
    public static final int AUTO_CHARGE_THRESHOLD_PERCENT = 80;
    /** Rezerwa baterii w planie trasy [%]. */
    public static final int RESERVE_PERCENT = 10;

    /** Repozytorium pojazdów. */
    private final VehicleRepository vehicleRepository;
    /** Publikowanie zdarzeń aplikacji. */
    private final ApplicationEventPublisher eventPublisher;

    /** Przyspieszenie symulacji ładowania w bazie. */
    @Value("${application.simulation.charging-speed}")
    private double chargingSpeed;

    /**
     * Zwraca średnie zużycie energii dla typu pojazdu.
     *
     * @param type typ pojazdu
     * @return zużycie w kWh/km
     */
    public double getBaseConsumption(VehicleType type) {
        if (type == null) {
            return 0.18;
        }
        return switch (type) {
            case OSOBOWY -> 0.18;
            case MALY_DOSTAWCZAK -> 0.22;
            case DUZY_DOSTAWCZAK -> 0.30;
        };
    }

    /**
     * Zwraca mnożnik zużycia zależny od temperatury.
     *
     * @param temperatureC temperatura w °C
     * @return mnożnik zużycia
     */
    public double getTemperatureFactor(double temperatureC) {
        if (temperatureC < -15) return 1.60;
        if (temperatureC < -5) return 1.45;
        if (temperatureC < 5) return 1.25;
        if (temperatureC < 10) return 1.10;
        if (temperatureC < 30) return 1.00;
        if (temperatureC < 35) return 1.10;
        return 1.20;
    }

    /**
     * Zwraca zużycie pojazdu albo średnie dla jego typu.
     *
     * @param vehicle pojazd
     * @return zużycie w kWh/km
     */
    public double getBaseConsumption(Vehicle vehicle) {
        if (vehicle.getConsumptionKWhPerKm() != null && vehicle.getConsumptionKWhPerKm() > 0) {
            return vehicle.getConsumptionKWhPerKm();
        }
        return getBaseConsumption(vehicle.getVehicleType());
    }

    /**
     * Zwraca zużycie pojazdu w danej temperaturze.
     *
     * @param vehicle pojazd
     * @param temperatureC temperatura w °C
     * @return zużycie w kWh/km
     */
    public double getConsumption(Vehicle vehicle, double temperatureC) {
        return getBaseConsumption(vehicle) * getTemperatureFactor(temperatureC);
    }

    /**
     * Zwraca mnożnik zużycia zależny od prędkości.
     *
     * @param speedKmh średnia prędkość w km/h
     * @return mnożnik zużycia
     */
    public static double getSpeedFactor(double speedKmh) {
        if (speedKmh <= 50) return 0.92;
        if (speedKmh <= 90) return 0.92 + (speedKmh - 50) / 40 * 0.08;
        return Math.min(1.6, 1.0 + (speedKmh - 90) * 0.009);
    }

    /**
     * Zwraca średni mnożnik prędkości dla trasy z OSRM.
     *
     * @param route trasa z OSRM
     * @return mnożnik zużycia dla trasy
     */
    public static double getRouteSpeedFactor(RouteResponseDto.Route route) {
        double weighted = 0;
        double totalKm = 0;
        if (route.getLegs() != null) {
            for (RouteResponseDto.Leg leg : route.getLegs()) {
                RouteResponseDto.Annotation annotation = leg.getAnnotation();
                if (annotation == null || annotation.getDistance() == null || annotation.getDuration() == null
                        || annotation.getDistance().size() != annotation.getDuration().size()) {
                    weighted = 0;
                    totalKm = 0;
                    break;
                }
                for (int i = 0; i < annotation.getDistance().size(); i++) {
                    double km = annotation.getDistance().get(i) / 1000.0;
                    double hours = annotation.getDuration().get(i) / 3600.0;
                    if (km <= 0 || hours <= 0) continue;
                    weighted += km * getSpeedFactor(km / hours);
                    totalKm += km;
                }
            }
        }
        if (totalKm > 0) {
            return weighted / totalKm;
        }
        // Liczy mnożnik ze średniej prędkości trasy
        return route.getDuration() != null && route.getDuration() > 0
                ? getSpeedFactor(route.getDistance() / 1000.0 / (route.getDuration() / 3600.0))
                : 1.0;
    }

    /** Parametry krzywej ładowania. */
    public static final double CHARGING_TAPER_SOC_PERCENT = 80;
    /** Mnożnik mocy ładowania powyżej 80%. */
    public static final double TAPER_POWER_FACTOR = 0.5;

    /**
     * Zwraca czas ładowania z uwzględnieniem krzywej ładowania.
     *
     * @param fromKWh energia początkowa w kWh
     * @param toKWh energia docelowa w kWh
     * @param capacityKWh pojemność baterii w kWh
     * @param powerKW moc ładowania w kW
     * @return czas ładowania w minutach
     */
    public static double chargingMinutes(double fromKWh, double toKWh, double capacityKWh, double powerKW) {
        double taperKWh = capacityKWh * CHARGING_TAPER_SOC_PERCENT / 100;
        double fastKWh = Math.max(0, Math.min(toKWh, taperKWh) - fromKWh);
        double slowKWh = Math.max(0, toKWh - Math.max(fromKWh, taperKWh));
        double hours = fastKWh / (powerKW * CHARGING_EFFICIENCY)
                + slowKWh / (powerKW * TAPER_POWER_FACTOR * CHARGING_EFFICIENCY);
        return hours * 60;
    }

    /**
     * Zwraca maksymalną moc ładowania pojazdu.
     *
     * @param vehicle pojazd
     * @return maksymalna moc ładowania w kW
     */
    public static double getMaxChargingPowerKW(Vehicle vehicle) {
        if (vehicle.getMaxChargingPowerKW() != null && vehicle.getMaxChargingPowerKW() > 0) {
            return vehicle.getMaxChargingPowerKW();
        }
        if (vehicle.getVehicleType() == null) {
            return 100.0;
        }
        return switch (vehicle.getVehicleType()) {
            case OSOBOWY -> 150.0;
            case MALY_DOSTAWCZAK -> 80.0;
            case DUZY_DOSTAWCZAK -> 110.0;
        };
    }

    /**
     * Zwraca moc ładowania: mniejszą z mocy stacji i pojazdu.
     *
     * @param stationPowerKW moc stacji w kW albo null
     * @param vehicleMaxPowerKW maksymalna moc pojazdu w kW
     * @return moc ładowania w kW
     */
    public static double getEffectiveChargingPowerKW(Double stationPowerKW, double vehicleMaxPowerKW) {
        double stationPower = stationPowerKW != null && stationPowerKW > 0 ? stationPowerKW : DEFAULT_CHARGER_POWER_KW;
        return Math.min(stationPower, vehicleMaxPowerKW);
    }

    /**
     * Rozlicza przejazd: baterię i przebieg.
     *
     * @param vehicle pojazd
     * @param distanceKm dystans w km
     * @param temperatureC temperatura w °C
     * @param chargedKWh energia doładowana po drodze w kWh
     */
    public void applyDrive(Vehicle vehicle, Double distanceKm, double temperatureC, double chargedKWh) {
        if (distanceKm == null) {
            return;
        }

        double usedKWh = distanceKm * getConsumption(vehicle, temperatureC);
        double changePercent = (chargedKWh - usedKWh) / vehicle.getBatteryCapacityKWh() * 100;
        vehicle.setStateOfCharge((int) Math.round(Math.clamp(vehicle.getStateOfCharge() + changePercent, 0.0, 100.0)));

        double mileage = vehicle.getTotalMileage() != null ? vehicle.getTotalMileage() : 0.0;
        vehicle.setTotalMileage(mileage + distanceKm);
    }

    /**
     * Ustawia baterię i przebieg według osi czasu symulacji.
     *
     * @param vehicle pojazd
     * @param energyKWh zużyta energia w kWh
     * @param distanceKm dystans w km
     */
    public void applySimulatedDrive(Vehicle vehicle, double energyKWh, double distanceKm) {
        double percent = energyKWh / vehicle.getBatteryCapacityKWh() * 100;
        vehicle.setStateOfCharge((int) Math.round(Math.clamp(percent, 0.0, 100.0)));
        double mileage = vehicle.getTotalMileage() != null ? vehicle.getTotalMileage() : 0.0;
        vehicle.setTotalMileage(mileage + distanceKm);
    }

    /**
     * Zdarzenie zakończenia ładowania w bazie.
     *
     * @param vehicleId ID pojazdu
     * @param registrationNumber numer rejestracyjny
     * @param baseName nazwa bazy
     */
    public record ChargingFinishedEvent(Long vehicleId, String registrationNumber, String baseName) {
    }

    /**
     * Rozpoczyna ładowanie w bazie do 100%.
     *
     * @param vehicle pojazd
     * @param chargerPowerKW moc ładowarki w kW
     */
    public void startCharging(Vehicle vehicle, double chargerPowerKW) {
        double missingKWh = (100 - vehicle.getStateOfCharge()) / 100.0 * vehicle.getBatteryCapacityKWh();
        double realSeconds = missingKWh / (chargerPowerKW * CHARGING_EFFICIENCY) * 3600;

        LocalDateTime now = LocalDateTime.now();
        vehicle.setStatus(VehicleStatus.LADOWANIE);
        vehicle.setChargingQueuedAt(null);
        vehicle.setChargingStartSoc(vehicle.getStateOfCharge());
        vehicle.setChargingStartedAt(now);
        vehicle.setChargingEndsAt(now.plus(Duration.ofMillis((long) (realSeconds / chargingSpeed * 1000))));
    }

    /** Co 5 s aktualizuje baterię ładowanych pojazdów i kończy ładowanie. */
    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void updateChargingVehicles() {
        LocalDateTime now = LocalDateTime.now();
        for (Vehicle vehicle : vehicleRepository.findByStatus(VehicleStatus.LADOWANIE)) {
            if (vehicle.getChargingEndsAt() == null) {
                continue; // Pomija ładowanie bez czasu zakończenia
            }

            if (now.isBefore(vehicle.getChargingEndsAt())) {
                double total = Duration.between(vehicle.getChargingStartedAt(), vehicle.getChargingEndsAt()).toMillis();
                double elapsed = Duration.between(vehicle.getChargingStartedAt(), now).toMillis();
                int startSoc = vehicle.getChargingStartSoc();
                vehicle.setStateOfCharge((int) Math.round(startSoc + (100 - startSoc) * elapsed / total));
            } else {
                vehicle.setStateOfCharge(100);
                vehicle.setStatus(VehicleStatus.DOSTEPNY);
                vehicle.setChargingStartSoc(null);
                vehicle.setChargingStartedAt(null);
                vehicle.setChargingEndsAt(null);
                // Informuje o zwolnieniu ładowarki
                eventPublisher.publishEvent(new ChargingFinishedEvent(vehicle.getId(), vehicle.getRegistrationNumber(), vehicle.getCurrentBase()));
            }
        }
    }
}
