package com.evfleet.systemzarzadzaniaflotaev.dto;

import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Szczegóły pojazdu dla menedżera.
 *
 * @param vehicleType typ pojazdu
 * @param estimatedRangeKm szacowany zasięg w km
 * @param finishedRoutes liczba zakończonych tras
 * @param lastRoute ostatnia zakończona trasa
 * @param activeRoute aktywne zlecenie
 * @param reports ostatnie zgłoszenia
 */
public record VehicleDetailsDto(VehicleType vehicleType, double estimatedRangeKm, long finishedRoutes,
                                RouteSummary lastRoute, RouteSummary activeRoute, List<ReportSummary> reports) {

    /**
     * Podsumowanie trasy pojazdu.
     *
     * @param id ID trasy
     * @param startAddress adres startowy
     * @param endAddress adres docelowy
     * @param driverName kierowca
     * @param status status trasy
     * @param distanceKm dystans w km
     * @param startedAt czas odbioru pojazdu
     * @param drivingMinutes czas jazdy w minutach
     * @param plannedCostPln koszt planowany w zł
     */
    public record RouteSummary(Long id, String startAddress, String endAddress, String driverName, String status,
                               Double distanceKm, LocalDateTime startedAt, Long drivingMinutes, Double plannedCostPln) {
    }

    /**
     * Podsumowanie zgłoszenia.
     *
     * @param description treść
     * @param type typ
     * @param employeeId ID pracownika
     * @param status status
     * @param createdAt data zgłoszenia
     */
    public record ReportSummary(String description, String type, String employeeId, String status, LocalDateTime createdAt) {
    }
}
