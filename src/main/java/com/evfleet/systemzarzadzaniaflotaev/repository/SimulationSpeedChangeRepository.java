package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.SimulationSpeedChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SimulationSpeedChangeRepository extends JpaRepository<SimulationSpeedChange, Long> {

    // Zwraca historię zmian przyspieszenia
    List<SimulationSpeedChange> findAllByOrderByChangedAtAsc();
}
