package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.dto.VehicleDetailsDto;
import com.evfleet.systemzarzadzaniaflotaev.dto.VehicleDto;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import com.evfleet.systemzarzadzaniaflotaev.service.VehicleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Endpointy pojazdów (/api/vehicles). */
@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    /** Serwis pojazdów. */
    private final VehicleService vehicleService;

    /**
     * Zwraca wszystkie pojazdy.
     *
     * @return lista pojazdów
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<List<VehicleDto>> getAllVehicles() {
        return ResponseEntity.ok(vehicleService.getAllVehicles());
    }

    /**
     * Dodaje pojazd.
     *
     * @param dto dane pojazdu
     * @return zapisany pojazd
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> saveVehicle(@Valid @RequestBody VehicleDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vehicleService.saveVehicle(dto));
    }

    /**
     * Usuwa pojazd.
     *
     * @param id ID pojazdu
     * @return 204 po usunięciu
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<Void> deleteVehicle(@PathVariable Long id) {
        vehicleService.deleteVehicle(id);
        return ResponseEntity.noContent().build();
    }


    /**
     * Blokuje lub odblokowuje pojazd.
     *
     * @param id ID pojazdu
     * @return pojazd ze zmienioną blokadą
     */
    @PutMapping("/{id}/block")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> toggleBlockVehicle(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.toggleBlockVehicle(id));
    }

    /**
     * Nowy typ i status pojazdu.
     *
     * @param vehicleType typ pojazdu
     * @param status status pojazdu
     */
    public record VehicleSettingsRequest(VehicleType vehicleType, VehicleStatus status) {
    }

    /**
     * Zmienia typ i status pojazdu.
     *
     * @param id ID pojazdu
     * @param request nowe ustawienia
     * @return zmieniony pojazd
     */
    @PatchMapping("/{id}/settings")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> updateVehicleSettings(@PathVariable Long id, @RequestBody VehicleSettingsRequest request) {
        return ResponseEntity.ok(vehicleService.updateVehicleSettings(id, request.vehicleType(), request.status()));
    }

    /**
     * Zwraca szczegóły pojazdu.
     *
     * @param id ID pojazdu
     * @return szczegóły pojazdu
     */
    @GetMapping("/{id}/details")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDetailsDto> getVehicleDetails(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.getVehicleDetails(id));
    }

    /**
     * Uruchamia ładowanie pojazdu w bazie.
     *
     * @param id ID pojazdu
     * @return pojazd po rozpoczęciu ładowania
     */
    @PostMapping("/{id}/charge")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> startCharging(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.startCharging(id));
    }
}