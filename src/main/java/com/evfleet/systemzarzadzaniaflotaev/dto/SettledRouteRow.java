package com.evfleet.systemzarzadzaniaflotaev.dto;

import java.time.LocalDateTime;

/**
 * Rozliczenie jednej zakończonej trasy do statystyk.
 *
 * @param routeId ID trasy
 * @param employeeId ID kierowcy
 * @param vehicleId ID pojazdu
 * @param orderKm dystans zlecenia do celu [km]
 * @param date data zakończenia trasy
 * @param distanceKm przejechany dystans [km]
 * @param energyKWh zużyta energia [kWh]
 * @param publicKWh energia ze stacji publicznych [kWh]
 * @param depotKWh energia z bazy [kWh]
 * @param publicCostPln koszt ładowania publicznego [zł]
 * @param depotCostPln koszt energii z bazy [zł]
 * @param workMinutes czas pracy kierowcy [min]
 * @param drivingMinutes czas jazdy [min]
 * @param chargingMinutes czas ładowania i oczekiwania [min]
 * @param driverCostPln koszt pracy kierowcy [zł]
 * @param totalCostPln koszt całkowity [zł]
 * @param chargingStops liczba postojów na ładowanie
 */
public record SettledRouteRow(Long routeId, String employeeId, Long vehicleId, Double orderKm, LocalDateTime date,
                              Double distanceKm, Double energyKWh, Double publicKWh, Double depotKWh,
                              Double publicCostPln, Double depotCostPln, Double workMinutes, Double drivingMinutes,
                              Double chargingMinutes, Double driverCostPln, Double totalCostPln,
                              Integer chargingStops) {
}
