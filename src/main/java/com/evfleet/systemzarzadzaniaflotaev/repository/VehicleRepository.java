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

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    // Zwraca pojazdy o danym statusie
    List<Vehicle> findByStatus(VehicleStatus status);

    // Sprawdza, czy istnieje pojazd o tym numerze
    boolean existsByRegistrationNumber(String registrationNumber);

    // Zwraca pojazd po numerze rejestracyjnym
    Optional<Vehicle> findByRegistrationNumber(String registrationNumber);

    // Zwraca pojazd z blokadą wiersza do zapisu
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> findByIdForUpdate(@Param("id") Long id);
}