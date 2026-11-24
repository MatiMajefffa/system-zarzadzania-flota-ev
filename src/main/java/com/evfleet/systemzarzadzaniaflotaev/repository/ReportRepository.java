package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repozytorium zgłoszeń. */
@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {
    /**
     * Zwraca zgłoszenia pojazdu.
     *
     * @param vehicleRegistration numer rejestracyjny pojazdu
     * @return zgłoszenia pojazdu
     */
    List<Report> findByVehicleRegistration(String vehicleRegistration);

    /**
     * Zwraca wszystkie zgłoszenia od najnowszego.
     *
     * @return zgłoszenia od najnowszego
     */
    List<Report> findAllByOrderByCreatedAtDesc();

    /**
     * Zwraca zgłoszenia pracownika od najnowszego.
     *
     * @param employeeId ID pracownika
     * @return zgłoszenia pracownika od najnowszego
     */
    List<Report> findByEmployeeIdOrderByCreatedAtDesc(String employeeId);

    /**
     * Zwraca zgłoszenie, jeśli należy do pracownika.
     *
     * @param id ID zgłoszenia
     * @param employeeId ID pracownika
     * @return zgłoszenie pracownika albo pusty wynik
     */
    Optional<Report> findByIdAndEmployeeId(Long id, String employeeId);
}
