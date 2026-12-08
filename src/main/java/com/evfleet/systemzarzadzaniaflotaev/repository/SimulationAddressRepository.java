package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.SimulationAddress;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repozytorium adresów docelowych symulacji floty. */
public interface SimulationAddressRepository extends JpaRepository<SimulationAddress, Long> {

    /**
     * Sprawdza, czy adres już jest w puli.
     *
     * @param label adres w postaci tekstu
     * @return true, jeśli adres istnieje
     */
    boolean existsByLabel(String label);
}
