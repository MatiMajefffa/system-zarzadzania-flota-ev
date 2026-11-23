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

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;

    // Pobieranie wszystkich pojazdów
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<List<VehicleDto>> getAllVehicles() {
        return ResponseEntity.ok(vehicleService.getAllVehicles());
    }

    // Dodawanie / Zapisywanie pojazdu
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> saveVehicle(@Valid @RequestBody VehicleDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vehicleService.saveVehicle(dto));
    }

    // Usunięcie pojazdu
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<Void> deleteVehicle(@PathVariable Long id) {
        vehicleService.deleteVehicle(id);
        return ResponseEntity.noContent().build();
    }

    // === NOWE ENDPOINTY ===

    // Blokowanie / Odblokowywanie pojazdu przez menedżera
    @PutMapping("/{id}/block")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> toggleBlockVehicle(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.toggleBlockVehicle(id));
    }

    public record VehicleSettingsRequest(VehicleType vehicleType, VehicleStatus status) {
    }

    @PatchMapping("/{id}/settings")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> updateVehicleSettings(@PathVariable Long id, @RequestBody VehicleSettingsRequest request) {
        return ResponseEntity.ok(vehicleService.updateVehicleSettings(id, request.vehicleType(), request.status()));
    }

    // Ostatnia trasa, aktualne zlecenie i zgłoszenia pojazdu
    @GetMapping("/{id}/details")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDetailsDto> getVehicleDetails(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.getVehicleDetails(id));
    }

    // Ręczne uruchomienie ładowania pojazdu w bazie
    @PostMapping("/{id}/charge")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<VehicleDto> startCharging(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.startCharging(id));
    }
}