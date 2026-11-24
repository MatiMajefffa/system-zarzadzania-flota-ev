package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.SimulationSpeedChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repozytorium historii zmian prędkości symulacji. */
@Repository
public interface SimulationSpeedChangeRepository extends JpaRepository<SimulationSpeedChange, Long> {

    /**
     * Zwraca historię zmian przyspieszenia.
     *
     * @return zmiany od najstarszej
     */
    List<SimulationSpeedChange> findAllByOrderByChangedAtAsc();
}
