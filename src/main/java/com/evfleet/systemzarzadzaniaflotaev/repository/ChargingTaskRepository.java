package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repozytorium zadań podłączenia pojazdu do ładowarki. */
@Repository
public interface ChargingTaskRepository extends JpaRepository<ChargingTask, Long> {

    /**
     * Zwraca zadania o danych statusach.
     *
     * @param statuses szukane statusy zadań
     * @return zadania od najstarszego
     */
    List<ChargingTask> findByStatusInOrderByCreatedAtAsc(Collection<String> statuses);

    /**
     * Zwraca zadania kierowcy o danych statusach.
     *
     * @param employeeId ID kierowcy
     * @param statuses szukane statusy zadań
     * @return zadania kierowcy od najstarszego
     */
    List<ChargingTask> findByEmployeeIdAndStatusInOrderByCreatedAtAsc(String employeeId, Collection<String> statuses);

    /**
     * Sprawdza, czy pojazd ma zadanie o danym statusie.
     *
     * @param vehicleId ID pojazdu
     * @param statuses szukane statusy zadań
     * @return true, jeśli pojazd ma takie zadanie
     */
    boolean existsByVehicleIdAndStatusIn(Long vehicleId, Collection<String> statuses);

    /**
     * Sprawdza, czy kierowca ma zadanie o danym statusie.
     *
     * @param employeeId ID kierowcy
     * @param statuses szukane statusy zadań
     * @return true, jeśli kierowca ma takie zadanie
     */
    boolean existsByEmployeeIdAndStatusIn(String employeeId, Collection<String> statuses);
}
