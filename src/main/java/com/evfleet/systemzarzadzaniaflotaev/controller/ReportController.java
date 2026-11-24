package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.repository.ReportRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/** Endpointy zgłoszeń (/api/reports). */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    /** Maksymalna długość treści zgłoszenia. */
    private static final int MAX_DESCRIPTION_LENGTH = 1000;
    /** Komunikat o złej długości treści. */
    private static final String INVALID_DESCRIPTION_MESSAGE = "Treść zgłoszenia musi mieć od 1 do 1000 znaków.";

    /**
     * Nowa treść zgłoszenia.
     *
     * @param description treść zgłoszenia
     */
    public record UpdateReportRequest(String description) {
    }

    /** Repozytorium zgłoszeń. */
    private final ReportRepository reportRepository;
    /** Repozytorium tras. */
    private final RouteEntityRepository routeRepository;

    /**
     * Zwraca wszystkie zgłoszenia od najnowszego.
     *
     * @return wszystkie zgłoszenia
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<Report>> getAllReports() {
        List<Report> reports = reportRepository.findAllByOrderByCreatedAtDesc();
        return ResponseEntity.ok(reports);
    }

    /**
     * Tworzy nowe zgłoszenie.
     *
     * @param report dane zgłoszenia
     * @return zapisane zgłoszenie albo komunikat błędu
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'DRIVER')")
    public ResponseEntity<?> createReport(@RequestBody Report report) {
        User currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.DRIVER) {
            String employeeId = String.valueOf(currentUser.getId());
            RouteEntity route = routeRepository.findTopByEmployeeIdOrderByIdDesc(employeeId)
                    .filter(lastRoute -> RouteEntity.STATUS_IN_PROGRESS.equals(lastRoute.getStatus()))
                    .orElse(null);
            if (route == null) {
                return ResponseEntity.status(409).body("Zgłoszenie można wysłać dopiero po odebraniu auta.");
            }
            if (!isValidDescription(report.getDescription())) {
                return ResponseEntity.badRequest().body(INVALID_DESCRIPTION_MESSAGE);
            }

            // Uzupełnia dane zgłoszenia kierowcy
            report.setId(null);
            report.setEmployeeId(employeeId);
            report.setVehicleRegistration(route.getVehicleRegistrationNumber());
            report.setType(Report.TYPE_SOS.equals(report.getType()) ? Report.TYPE_SOS : Report.TYPE_ISSUE);
            report.setStatus("NOWY");
            report.setCreatedAt(LocalDateTime.now());
        }

        Report savedReport = reportRepository.save(report);
        return ResponseEntity.ok(savedReport);
    }

    /**
     * Zwraca zgłoszenia zalogowanego kierowcy.
     *
     * @return zgłoszenia zalogowanego kierowcy
     */
    @GetMapping("/mine")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<List<Report>> getMyReports() {
        return ResponseEntity.ok(reportRepository.findByEmployeeIdOrderByCreatedAtDesc(currentEmployeeId()).stream()
                .filter(report -> !Report.TYPE_ROUTE_STATUS.equals(report.getType()))
                .toList());
    }

    /**
     * Zmienia treść zgłoszenia kierowcy.
     *
     * @param id ID zgłoszenia
     * @param request nowa treść
     * @return zmienione zgłoszenie albo komunikat błędu
     */
    @PutMapping("/mine/{id}")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<?> updateMyReport(@PathVariable Long id, @RequestBody UpdateReportRequest request) {
        if (!isValidDescription(request.description())) {
            return ResponseEntity.badRequest().body(INVALID_DESCRIPTION_MESSAGE);
        }

        Report report = findEditableReport(id);
        if (report == null) {
            return ResponseEntity.notFound().build();
        }
        report.setDescription(request.description().trim());
        report.setStatus("NIEODCZYTANY");
        return ResponseEntity.ok(reportRepository.save(report));
    }

    /**
     * Usuwa zgłoszenie kierowcy.
     *
     * @param id ID zgłoszenia
     * @return 204 albo 404
     */
    @DeleteMapping("/mine/{id}")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<Void> deleteMyReport(@PathVariable Long id) {
        Report report = findEditableReport(id);
        if (report == null) {
            return ResponseEntity.notFound().build();
        }
        reportRepository.delete(report);
        return ResponseEntity.noContent().build();
    }

    /**
     * Zwraca zgłoszenie kierowcy, które można edytować.
     *
     * @param id ID zgłoszenia
     * @return zgłoszenie albo null
     */
    private Report findEditableReport(Long id) {
        return reportRepository.findByIdAndEmployeeId(id, currentEmployeeId())
                .filter(report -> !Report.TYPE_SOS.equals(report.getType()) && !Report.TYPE_ROUTE_STATUS.equals(report.getType()))
                .orElse(null);
    }

    /**
     * Zwraca ID zalogowanego użytkownika.
     *
     * @return ID zalogowanego użytkownika
     */
    private String currentEmployeeId() {
        return String.valueOf(SecurityUtils.getCurrentUserId());
    }

    /**
     * Sprawdza długość treści zgłoszenia.
     *
     * @param description treść zgłoszenia
     * @return true, jeśli długość jest poprawna
     */
    private boolean isValidDescription(String description) {
        return StringUtils.hasText(description) && description.length() <= MAX_DESCRIPTION_LENGTH;
    }

    /**
     * Zmienia status zgłoszenia.
     *
     * @param id ID zgłoszenia
     * @param status nowy status
     * @return zmienione zgłoszenie albo 404
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<Report> updateReportStatus(@PathVariable Long id, @RequestParam String status) {
        return reportRepository.findById(id)
                .map(report -> {
                    report.setStatus(status);
                    return ResponseEntity.ok(reportRepository.save(report));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Usuwa zgłoszenie.
     *
     * @param id ID zgłoszenia
     * @return 204 albo 404
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<Void> deleteReport(@PathVariable Long id) {
        if (reportRepository.existsById(id)) {
            reportRepository.deleteById(id);
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
