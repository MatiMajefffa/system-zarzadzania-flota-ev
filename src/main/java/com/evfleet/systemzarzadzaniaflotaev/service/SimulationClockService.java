package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.SimulationSpeedChange;
import com.evfleet.systemzarzadzaniaflotaev.repository.SimulationSpeedChangeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Zegar symulacji przejazdów z przyspieszeniem, które menedżer może zmieniać w trakcie działania.
 * Czas symulacji między dwiema chwilami to suma odcinków, z których każdy biegnie z prędkością
 * obowiązującą w danym okresie, więc wynik zależy tylko od historii zmian i jest powtarzalny.
 */
@Service
public class SimulationClockService {

    public static final double MIN_SPEED = 1;
    public static final double MAX_SPEED = 600;

    // Data, od której obowiązuje prędkość domyślna, gdy nikt jej jeszcze nie zmieniał
    private static final LocalDateTime BEGINNING = LocalDateTime.of(2000, 1, 1, 0, 0);

    private final SimulationSpeedChangeRepository repository;
    private final double defaultSpeed;

    // Historia zmian rzadko się zmienia, a odczytywana jest przy każdym zapytaniu o pozycję.
    // Odświeżana co kilka sekund, żeby zmiana z innej instancji aplikacji też była widoczna.
    private static final Duration CACHE_TTL = Duration.ofSeconds(10);
    private volatile List<SimulationSpeedChange> changes;
    private volatile LocalDateTime loadedAt = LocalDateTime.MIN;

    public SimulationClockService(SimulationSpeedChangeRepository repository,
                                  @Value("${application.simulation.driving-speed}") double defaultSpeed) {
        this.repository = repository;
        this.defaultSpeed = defaultSpeed;
    }

    public double getCurrentSpeed() {
        List<SimulationSpeedChange> history = history();
        return history.get(history.size() - 1).getSpeed();
    }

    public synchronized double setSpeed(double speed) {
        double clamped = Math.clamp(speed, MIN_SPEED, MAX_SPEED);
        if (repository.count() == 0) {
            // Zapis prędkości domyślnej, żeby trasy sprzed pierwszej zmiany liczyły się jak dotąd
            repository.save(new SimulationSpeedChange(BEGINNING, defaultSpeed));
        }
        repository.save(new SimulationSpeedChange(LocalDateTime.now(), clamped));
        changes = null;
        return clamped;
    }

    // Ile sekund symulacji upłynęło między dwiema chwilami czasu rzeczywistego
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
     * Chwila czasu rzeczywistego, w której od "from" upłynie podany czas symulacji.
     * Przyszłość liczona jest z obecnym przyspieszeniem, więc po jego zmianie ETA się przelicza.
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
