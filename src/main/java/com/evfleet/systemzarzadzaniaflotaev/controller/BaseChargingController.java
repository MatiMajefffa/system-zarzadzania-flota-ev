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

/** Endpointy ładowarek w bazach (/api/base-charging). */
@RestController
@RequestMapping("/api/base-charging")
@RequiredArgsConstructor
public class BaseChargingController {

    /** Serwis ładowania w bazach. */
    private final BaseChargingService baseChargingService;

    /**
     * Zlecenie podłączenia pojazdu kierowcy.
     *
     * @param vehicleId ID pojazdu
     * @param employeeId ID kierowcy
     */
    public record AssignTaskRequest(Long vehicleId, String employeeId) {
    }

    /**
     * Zwraca zajętość ładowarek i kolejkę w każdej bazie.
     *
     * @return stan ładowarek w bazach
     */
    @GetMapping("/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<BaseChargingService.BaseChargingStatus>> getStatus() {
        return ResponseEntity.ok(baseChargingService.getStatus());
    }

    /**
     * Zleca kierowcy podłączenie pojazdu do ładowarki.
     *
     * @param request dane zlecenia
     * @return utworzone zadanie albo komunikat błędu
     */
    @PostMapping("/tasks")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> assignTask(@RequestBody AssignTaskRequest request) {
        return handle(() -> baseChargingService.assignTask(request.vehicleId(), request.employeeId()));
    }

    /**
     * Anuluje zlecenie podłączenia.
     *
     * @param id ID zadania
     * @return anulowane zadanie albo komunikat błędu
     */
    @PostMapping("/tasks/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> cancelTask(@PathVariable Long id) {
        return handle(() -> baseChargingService.cancelTask(id));
    }

    /**
     * Zwraca zadania podłączenia zalogowanego kierowcy.
     *
     * @return zadania zalogowanego kierowcy
     */
    @GetMapping("/tasks/mine")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<List<BaseChargingService.ChargingTaskDto>> getMyTasks() {
        return ResponseEntity.ok(baseChargingService.getTasksForDriver(String.valueOf(SecurityUtils.getCurrentUserId())));
    }

    /**
     * Potwierdza podłączenie pojazdu przez kierowcę.
     *
     * @param id ID zadania
     * @return wykonane zadanie albo komunikat błędu
     */
    @PostMapping("/tasks/{id}/complete")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<?> completeTask(@PathVariable Long id) {
        return handle(() -> baseChargingService.completeTask(id, String.valueOf(SecurityUtils.getCurrentUserId())));
    }

    /**
     * Wykonuje akcję i zamienia błąd na odpowiedź z komunikatem.
     *
     * @param action operacja do wykonania
     * @return wynik operacji albo komunikat błędu
     */
    private ResponseEntity<?> handle(java.util.function.Supplier<Object> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason()));
        }
    }
}
