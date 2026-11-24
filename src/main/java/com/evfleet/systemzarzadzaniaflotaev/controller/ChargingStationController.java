package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.dto.ChargingStationDto;
import com.evfleet.systemzarzadzaniaflotaev.dto.StationSyncResultDto;
import com.evfleet.systemzarzadzaniaflotaev.service.ChargingStationService;
import com.evfleet.systemzarzadzaniaflotaev.service.ChargingStationSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Endpointy stacji ładowania (/api/charging-stations). */
@RestController
@RequestMapping("/api/charging-stations")
@RequiredArgsConstructor
public class ChargingStationController {

    /** Serwis stacji. */
    private final ChargingStationService stationService;
    /** Serwis synchronizacji stacji. */
    private final ChargingStationSyncService syncService;

    /**
     * Zwraca wszystkie stacje ładowania.
     *
     * @return lista stacji
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<List<ChargingStationDto>> getAllStations() {
        return ResponseEntity.ok(stationService.getAllStations());
    }

    /**
     * Pobiera stacje z EIPA (zapasowo z OpenChargeMap).
     *
     * @return wynik synchronizacji
     */
    @PostMapping("/sync")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<?> syncExternalStations() {
        try {
            StationSyncResultDto result = syncService.syncStations();
            return ResponseEntity.ok(result);
        } catch (ResponseStatusException e) {
            // Zwraca komunikat błędu do panelu
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason()));
        }
    }

    /**
     * Zwraca stacje w promieniu od punktu.
     *
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @param radiusKm promień w km
     * @return stacje w promieniu
     */
    @GetMapping("/nearby")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<List<ChargingStationDto>> getStationsNearby(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(defaultValue = "10.0") double radiusKm) {
        return ResponseEntity.ok(stationService.getStationsNearby(latitude, longitude, radiusKm));
    }
}