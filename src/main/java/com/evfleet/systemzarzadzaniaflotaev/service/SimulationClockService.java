package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.SimulationSpeedChange;
import com.evfleet.systemzarzadzaniaflotaev.repository.SimulationSpeedChangeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/** Zegar symulacji przejazdów ze zmiennym przyspieszeniem. */
@Service
public class SimulationClockService {

    /** Najmniejsza prędkość symulacji. */
    public static final double MIN_SPEED = 1;
    /** Największa prędkość symulacji. */
    public static final double MAX_SPEED = 600;

    /** Początek obowiązywania prędkości domyślnej. */
    private static final LocalDateTime BEGINNING = LocalDateTime.of(2000, 1, 1, 0, 0);

    /** Repozytorium zmian prędkości. */
    private final SimulationSpeedChangeRepository repository;
    /** Prędkość domyślna z konfiguracji. */
    private final double defaultSpeed;

    /** Zapamiętana historia zmian przyspieszenia. */
    private static final Duration CACHE_TTL = Duration.ofSeconds(10);
    /** Zapamiętana historia zmian. */
    private volatile List<SimulationSpeedChange> changes;
    /** Czas wczytania historii. */
    private volatile LocalDateTime loadedAt = LocalDateTime.MIN;

    /**
     * Tworzy zegar z prędkością domyślną z konfiguracji.
     *
     * @param repository repozytorium zmian prędkości
     * @param defaultSpeed prędkość domyślna
     */
    public SimulationClockService(SimulationSpeedChangeRepository repository,
                                  @Value("${application.simulation.driving-speed}") double defaultSpeed) {
        this.repository = repository;
        this.defaultSpeed = defaultSpeed;
    }

    /**
     * Zwraca aktualne przyspieszenie.
     *
     * @return aktualna prędkość
     */
    public double getCurrentSpeed() {
        List<SimulationSpeedChange> history = history();
        return history.get(history.size() - 1).getSpeed();
    }

    /**
     * Zapisuje nowe przyspieszenie.
     *
     * @param speed nowa prędkość
     * @return zapisana prędkość po przycięciu do zakresu
     */
    public synchronized double setSpeed(double speed) {
        double clamped = Math.clamp(speed, MIN_SPEED, MAX_SPEED);
        if (repository.count() == 0) {
            // Zapisuje prędkość domyślną przy pierwszej zmianie
            repository.save(new SimulationSpeedChange(BEGINNING, defaultSpeed));
        }
        repository.save(new SimulationSpeedChange(LocalDateTime.now(), clamped));
        changes = null;
        return clamped;
    }

    /**
     * Zwraca czas symulacji między dwiema chwilami.
     *
     * @param from początek okresu
     * @param to koniec okresu
     * @return czas symulowany w sekundach
     */
    public double simulatedSeconds(LocalDateTime from, LocalDateTime to) {
        if (!to.isAfter(from)) {
            return 0;
        }
        List<SimulationSpeedChange> history = history();
        double total = 0;
        for (int i = 0; i < history.size(); i++) {
            LocalDateTime periodStart = history.get(i).getChangedAt();
            LocalDateTime periodEnd = i + 1 < history.size() ? history.get(i + 1).getChangedAt() : LocalDateTime.MAX;
            LocalDateTime start = from.isAfter(periodStart) ? from : periodStart;
            LocalDateTime end = to.isBefore(periodEnd) ? to : periodEnd;
            if (end.isAfter(start)) {
                total += Duration.between(start, end).toMillis() / 1000.0 * history.get(i).getSpeed();
            }
        }
        return total;
    }

    /**
     * Zwraca godzinę, o której upłynie podany czas symulacji.
     *
     * @param from moment początkowy
     * @param simulatedSeconds czas symulowany w sekundach
     * @return moment rzeczywisty
     */
    public LocalDateTime realTimeAfter(LocalDateTime from, double simulatedSeconds) {
        List<SimulationSpeedChange> history = history();
        double remaining = simulatedSeconds;
        LocalDateTime cursor = from;
        for (int i = 0; i < history.size(); i++) {
            LocalDateTime periodEnd = i + 1 < history.size() ? history.get(i + 1).getChangedAt() : null;
            if (periodEnd != null && !periodEnd.isAfter(cursor)) {
                continue;
            }
            double speed = history.get(i).getSpeed();
            if (periodEnd == null) {
                return cursor.plus(Duration.ofMillis((long) (remaining / speed * 1000)));
            }
            double available = Duration.between(cursor, periodEnd).toMillis() / 1000.0 * speed;
            if (available >= remaining) {
                return cursor.plus(Duration.ofMillis((long) (remaining / speed * 1000)));
            }
            remaining -= available;
            cursor = periodEnd;
        }
        return cursor.plus(Duration.ofMillis((long) (remaining / getCurrentSpeed() * 1000)));
    }

    /**
     * Zwraca historię zmian przyspieszenia, odświeżaną co 10 s.
     *
     * @return historia zmian prędkości
     */
    private List<SimulationSpeedChange> history() {
        List<SimulationSpeedChange> cached = changes;
        if (cached == null || loadedAt.plus(CACHE_TTL).isBefore(LocalDateTime.now())) {
            cached = repository.findAllByOrderByChangedAtAsc();
            if (cached.isEmpty()) {
                cached = List.of(new SimulationSpeedChange(BEGINNING, defaultSpeed));
            }
            changes = cached;
            loadedAt = LocalDateTime.now();
        }
        return cached;
    }
}
