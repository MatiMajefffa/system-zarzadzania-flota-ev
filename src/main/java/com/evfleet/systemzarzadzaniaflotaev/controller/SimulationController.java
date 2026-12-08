package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.service.FleetSimulationService;
import com.evfleet.systemzarzadzaniaflotaev.service.SimulationClockService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/simulation")
@RequiredArgsConstructor
public class SimulationController {

    private final SimulationClockService clockService;
    private final FleetSimulationService fleetSimulationService;

    /**
     * Parametry uruchomienia symulacji floty.
     *
     * @param days liczba symulowanych dni (kończy się wczoraj)
     */
    public record FleetRunRequest(Integer days) {
    }

    public record SpeedDto(double speed) {
    }

    // Zwraca przyspieszenie symulacji
    @GetMapping("/speed")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<SpeedDto> getSpeed() {
        return ResponseEntity.ok(new SpeedDto(clockService.getCurrentSpeed()));
    }

    // Ustawia przyspieszenie symulacji
    @PutMapping("/speed")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<SpeedDto> setSpeed(@RequestBody SpeedDto request) {
        return ResponseEntity.ok(new SpeedDto(clockService.setSpeed(request.speed())));
    }

    /**
     * Uruchamia symulację floty w tle. Usuwa obecne trasy i zastępuje je wynikiem symulacji.
     *
     * @param request liczba dni
     * @return stan symulacji albo komunikat błędu
     */
    @PostMapping("/fleet")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> runFleetSimulation(@RequestBody FleetRunRequest request) {
        int days = request != null && request.days() != null ? request.days() : 0;
        if (days < 1 || days > FleetSimulationService.MAX_DAYS) {
            return ResponseEntity.badRequest().body("Liczba dni musi być od 1 do " + FleetSimulationService.MAX_DAYS + ".");
        }
        if (!fleetSimulationService.start(days)) {
            return ResponseEntity.status(409).body("Symulacja już trwa.");
        }
        return ResponseEntity.ok(fleetSimulationService.getStatus());
    }

    /**
     * Zwraca stan symulacji floty.
     *
     * @return stan symulacji
     */
    @GetMapping("/fleet")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<FleetSimulationService.SimulationStatus> getFleetSimulation() {
        return ResponseEntity.ok(fleetSimulationService.getStatus());
    }

    /**
     * Zwraca parametry scenariusza symulacji floty.
     *
     * @return parametry scenariusza
     */
    @GetMapping("/fleet/settings")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<FleetSimulationService.Settings> getFleetSimulationSettings() {
        return ResponseEntity.ok(fleetSimulationService.getSettings());
    }
}
