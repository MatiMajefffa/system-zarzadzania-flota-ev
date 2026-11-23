package com.evfleet.systemzarzadzaniaflotaev.controller;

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
}
