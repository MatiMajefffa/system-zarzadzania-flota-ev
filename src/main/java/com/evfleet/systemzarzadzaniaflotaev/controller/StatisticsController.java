package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.service.StatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Statystyki firmy dla menedżera. */
@RestController
@RequestMapping("/api/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    /** Najdłuższy okres raportu w dniach. */
    private static final long MAX_DAYS = 400;

    private final StatisticsService statisticsService;

    /**
     * Zwraca statystyki za okres (domyślnie ostatnie 30 dni).
     *
     * @param from pierwszy dzień okresu
     * @param to ostatni dzień okresu (włącznie)
     * @return raport statystyk albo komunikat błędu
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> getStatistics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(29);
        if (start.isAfter(end)) {
            return ResponseEntity.badRequest().body("Data początkowa jest późniejsza niż końcowa.");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_DAYS) {
            return ResponseEntity.badRequest().body("Okres może mieć najwyżej " + MAX_DAYS + " dni.");
        }
        return ResponseEntity.ok(statisticsService.getReport(start, end));
    }
}
