package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.security.SecurityUtils;
import com.evfleet.systemzarzadzaniaflotaev.service.BaseChargingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/base-charging")
@RequiredArgsConstructor
public class BaseChargingController {

    private final BaseChargingService baseChargingService;

    public record AssignTaskRequest(Long vehicleId, String employeeId) {
    }

    // Zajętość ładowarek i kolejka w każdej bazie (panel menedżera)
    @GetMapping("/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<BaseChargingService.BaseChargingStatus>> getStatus() {
        return ResponseEntity.ok(baseChargingService.getStatus());
    }

    // Zlecenie kierowcy podstawienia auta z kolejki pod ładowarkę
    @PostMapping("/tasks")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> assignTask(@RequestBody AssignTaskRequest request) {
        return handle(() -> baseChargingService.assignTask(request.vehicleId(), request.employeeId()));
    }

    @PostMapping("/tasks/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> cancelTask(@PathVariable Long id) {
        return handle(() -> baseChargingService.cancelTask(id));
    }

    // Zadania podłączenia zalogowanego kierowcy
    @GetMapping("/tasks/mine")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<List<BaseChargingService.ChargingTaskDto>> getMyTasks() {
        return ResponseEntity.ok(baseChargingService.getTasksForDriver(String.valueOf(SecurityUtils.getCurrentUserId())));
    }

    // Kierowca potwierdza, że podłączył pojazd do ładowarki
    @PostMapping("/tasks/{id}/complete")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<?> completeTask(@PathVariable Long id) {
        return handle(() -> baseChargingService.completeTask(id, String.valueOf(SecurityUtils.getCurrentUserId())));
    }

    // Komunikat błędu (np. "wszystkie ładowarki zajęte") trafia do panelu jako pole message
    private ResponseEntity<?> handle(java.util.function.Supplier<Object> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason()));
        }
    }
}
