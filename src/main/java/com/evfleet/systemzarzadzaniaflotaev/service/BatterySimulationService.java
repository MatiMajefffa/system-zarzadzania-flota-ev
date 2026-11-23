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

@Service
@RequiredArgsConstructor
public class BatterySimulationService {

    public static final double DEFAULT_CHARGER_POWER_KW = 22.0;
    public static final double CHARGING_EFFICIENCY = 0.9;
    public static final int AUTO_CHARGE_THRESHOLD_PERCENT = 80;
    // Energia, której plan trasy nie pozwala zużyć w żadnym punkcie przejazdu
    public static final int RESERVE_PERCENT = 10;

    private final VehicleRepository vehicleRepository;
    private final ApplicationEventPublisher eventPublisher;

    // Ile razy symulacja ładowania biegnie szybciej niż w rzeczywistości (60 = 1 godzina w 1 minutę)
    @Value("${application.simulation.charging-speed}")
    private double chargingSpeed;

    // Średnie zużycie w kWh/km dla typu pojazdu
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

    // Mnożnik zużycia: ogrzewanie przy chłodzie, klimatyzacja przy upale, 10-30°C to warunki normalne
    public double getTemperatureFactor(double temperatureC) {
        if (temperatureC < -15) return 1.60;
        if (temperatureC < -5) return 1.45;
        if (temperatureC < 5) return 1.25;
        if (temperatureC < 10) return 1.10;
        if (temperatureC < 30) return 1.00;
        if (temperatureC < 35) return 1.10;
        return 1.20;
    }

    // Zużycie konkretnego pojazdu, a gdy go nie podano, średnie dla jego typu
    public double getBaseConsumption(Vehicle vehicle) {
        if (vehicle.getConsumptionKWhPerKm() != null && vehicle.getConsumptionKWhPerKm() > 0) {
            return vehicle.getConsumptionKWhPerKm();
        }
        return getBaseConsumption(vehicle.getVehicleType());
    }

    public double getConsumption(Vehicle vehicle, double temperatureC) {
        return getBaseConsumption(vehicle) * getTemperatureFactor(temperatureC);
    }

    /**
     * Mnożnik zużycia od prędkości: w mieście trochę mniej (częsta rekuperacja), do 90 km/h zużycie
     * nominalne, powyżej rośnie przez opór powietrza (ok. +27% przy 120 km/h, +45% przy 140 km/h).
     */
    public static double getSpeedFactor(double speedKmh) {
        if (speedKmh <= 50) return 0.92;
        if (speedKmh <= 90) return 0.92 + (speedKmh - 50) / 40 * 0.08;
        return Math.min(1.6, 1.0 + (speedKmh - 90) * 0.009);
    }

    // Średni mnożnik dla trasy z OSRM, ważony dystansem fragmentów (każdy fragment ma własną prędkość)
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
        // Bez szczegółów: średnia prędkość całej trasy
        return route.getDuration() != null && route.getDuration() > 0
                ? getSpeedFactor(route.getDistance() / 1000.0 / (route.getDuration() / 3600.0))
                : 1.0;
    }

    // Uproszczona krzywa ładowania: do 80% pełna moc, powyżej połowa mocy
    public static final double CHARGING_TAPER_SOC_PERCENT = 80;
    public static final double TAPER_POWER_FACTOR = 0.5;

    public static double chargingMinutes(double fromKWh, double toKWh, double capacityKWh, double powerKW) {
        double taperKWh = capacityKWh * CHARGING_TAPER_SOC_PERCENT / 100;
        double fastKWh = Math.max(0, Math.min(toKWh, taperKWh) - fromKWh);
        double slowKWh = Math.max(0, toKWh - Math.max(fromKWh, taperKWh));
        double hours = fastKWh / (powerKW * CHARGING_EFFICIENCY)
                + slowKWh / (powerKW * TAPER_POWER_FACTOR * CHARGING_EFFICIENCY);
        return hours * 60;
    }

    // Maksymalna moc ładowania DC pojazdu; typowe wartości dla typu, gdy pojazd nie ma jej podanej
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

    // Ładowanie idzie z mocą słabszego z dwóch: stacji albo pojazdu
    public static double getEffectiveChargingPowerKW(Double stationPowerKW, double vehicleMaxPowerKW) {
        double stationPower = stationPowerKW != null && stationPowerKW > 0 ? stationPowerKW : DEFAULT_CHARGER_POWER_KW;
        return Math.min(stationPower, vehicleMaxPowerKW);
    }

    // Rozlicza przejechany odcinek: energia zużyta, energia z postojów ładowania i przebieg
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

    // Rozlicza odcinek z osi czasu symulacji trasy: poziom baterii wynika z niej wprost
    public void applySimulatedDrive(Vehicle vehicle, double energyKWh, double distanceKm) {
        double percent = energyKWh / vehicle.getBatteryCapacityKWh() * 100;
        vehicle.setStateOfCharge((int) Math.round(Math.clamp(percent, 0.0, 100.0)));
        double mileage = vehicle.getTotalMileage() != null ? vehicle.getTotalMileage() : 0.0;
        vehicle.setTotalMileage(mileage + distanceKm);
    }

    // Pojazd podłączony do ładowarki w bazie skończył się ładować i zwolnił stanowisko
    public record ChargingFinishedEvent(Long vehicleId, String registrationNumber, String baseName) {
    }

    // Rozpoczyna ładowanie w bazie do 100%; czas zależy od brakującej energii i mocy ładowarki bazy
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

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void updateChargingVehicles() {
        LocalDateTime now = LocalDateTime.now();
        for (Vehicle vehicle : vehicleRepository.findByStatus(VehicleStatus.LADOWANIE)) {
            if (vehicle.getChargingEndsAt() == null) {
                continue; // Status ustawiony ręcznie w formularzu, bez symulowanego ładowania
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
                // Stanowisko jest wolne: kolejka w bazie może dostać kolejne auto
                eventPublisher.publishEvent(new ChargingFinishedEvent(vehicle.getId(), vehicle.getRegistrationNumber(), vehicle.getCurrentBase()));
            }
        }
    }
}
