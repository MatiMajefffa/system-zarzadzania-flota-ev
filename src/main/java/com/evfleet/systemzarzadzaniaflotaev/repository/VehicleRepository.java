package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repozytorium pojazdów. */
@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    /**
     * Zwraca pojazdy o danym statusie.
     *
     * @param status status pojazdu
     * @return pojazdy o tym statusie
     */
    List<Vehicle> findByStatus(VehicleStatus status);

    /**
     * Sprawdza, czy istnieje pojazd o tym numerze.
     *
     * @param registrationNumber numer rejestracyjny
     * @return true, jeśli pojazd istnieje
     */
    boolean existsByRegistrationNumber(String registrationNumber);

    /**
     * Zwraca pojazd po numerze rejestracyjnym.
     *
     * @param registrationNumber numer rejestracyjny
     * @return pojazd albo pusty wynik
     */
    Optional<Vehicle> findByRegistrationNumber(String registrationNumber);

    /**
     * Zwraca pojazd z blokadą wiersza do zapisu.
     *
     * @param id ID pojazdu
     * @return zablokowany do zapisu pojazd albo pusty wynik
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> findByIdForUpdate(@Param("id") Long id);
}