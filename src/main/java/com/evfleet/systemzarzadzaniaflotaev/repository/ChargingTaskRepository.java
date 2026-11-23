package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ChargingTaskRepository extends JpaRepository<ChargingTask, Long> {

    // Zwraca zadania o danych statusach
    List<ChargingTask> findByStatusInOrderByCreatedAtAsc(Collection<String> statuses);

    // Zwraca zadania kierowcy o danych statusach
    List<ChargingTask> findByEmployeeIdAndStatusInOrderByCreatedAtAsc(String employeeId, Collection<String> statuses);

    // Sprawdza, czy pojazd ma zadanie o danym statusie
    boolean existsByVehicleIdAndStatusIn(Long vehicleId, Collection<String> statuses);

    // Sprawdza, czy kierowca ma zadanie o danym statusie
    boolean existsByEmployeeIdAndStatusIn(String employeeId, Collection<String> statuses);
}
