package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.SimulationSpeedChange;
import com.evfleet.systemzarzadzaniaflotaev.repository.SimulationSpeedChangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Testy jednostkowe zegara symulacji ze zmiennym przyspieszeniem. */
@DisplayName("SimulationClockService – czas symulacji")
class SimulationClockServiceTest {

    /** Chwila odniesienia testów. */
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 12, 0);

    /** Atrapa repozytorium historii przyspieszenia. */
    private SimulationSpeedChangeRepository repository;
    /** Testowany zegar z przyspieszeniem domyślnym ×10. */
    private SimulationClockService clock;

    /** Tworzy zegar z atrapą repozytorium. */
    @BeforeEach
    void setUp() {
        repository = mock(SimulationSpeedChangeRepository.class);
        clock = new SimulationClockService(repository, 10);
    }

    /** Sprawdza przyspieszenie domyślne bez historii zmian. */
    @Test
    @DisplayName("T-ZEG-01: brak historii → 60 s rzeczywiste = 600 s symulacji (×10)")
    void defaultSpeedWithoutHistory() {
        when(repository.findAllByOrderByChangedAtAsc()).thenReturn(List.of());
        assertThat(clock.getCurrentSpeed()).isEqualTo(10.0);
        assertThat(clock.simulatedSeconds(T0, T0.plusSeconds(60))).isCloseTo(600, within(1e-6));
    }

    /** Sprawdza, że odwrócony przedział daje zero. */
    @Test
    @DisplayName("T-ZEG-02: koniec przed początkiem → 0 s")
    void reversedIntervalIsZero() {
        assertThat(clock.simulatedSeconds(T0, T0.minusSeconds(5))).isZero();
        assertThat(clock.simulatedSeconds(T0, T0)).isZero();
    }

    /** Sprawdza sumowanie czasu przy zmianie przyspieszenia w trakcie przedziału. */
    @Test
    @DisplayName("T-ZEG-03: 30 s przy ×10 + 30 s przy ×60 = 2100 s symulacji")
    void speedChangeInsideInterval() {
        when(repository.findAllByOrderByChangedAtAsc()).thenReturn(List.of(
                new SimulationSpeedChange(LocalDateTime.of(2000, 1, 1, 0, 0), 10),
                new SimulationSpeedChange(T0.plusSeconds(30), 60)));
        assertThat(clock.simulatedSeconds(T0, T0.plusSeconds(60))).isCloseTo(2100, within(1e-6));
    }

    /** Sprawdza, że przeliczenie odwrotne daje tę samą chwilę. */
    @Test
    @DisplayName("T-ZEG-04: realTimeAfter jest odwrotnością simulatedSeconds")
    void realTimeAfterIsInverse() {
        when(repository.findAllByOrderByChangedAtAsc()).thenReturn(List.of(
                new SimulationSpeedChange(LocalDateTime.of(2000, 1, 1, 0, 0), 10),
                new SimulationSpeedChange(T0.plusSeconds(30), 60)));
        assertThat(clock.realTimeAfter(T0, 2100)).isEqualTo(T0.plusSeconds(60));
        assertThat(clock.realTimeAfter(T0, 150)).isEqualTo(T0.plusSeconds(15));
    }

    /** Sprawdza ograniczenie przyspieszenia do zakresu 1–600. */
    @Test
    @DisplayName("T-ZEG-05: przyspieszenie jest ograniczane do zakresu ×1 … ×600")
    void setSpeedIsClamped() {
        when(repository.count()).thenReturn(1L);
        assertThat(clock.setSpeed(1000)).isEqualTo(600.0);
        assertThat(clock.setSpeed(0)).isEqualTo(1.0);
        assertThat(clock.setSpeed(25)).isEqualTo(25.0);
    }

    /** Sprawdza zapis prędkości domyślnej przy pierwszej zmianie. */
    @Test
    @DisplayName("T-ZEG-06: pierwsza zmiana zapisuje też prędkość domyślną (historia od początku)")
    void firstChangeStoresDefault() {
        when(repository.count()).thenReturn(0L);
        clock.setSpeed(30);
        verify(repository, times(2)).save(any(SimulationSpeedChange.class));
    }
}
