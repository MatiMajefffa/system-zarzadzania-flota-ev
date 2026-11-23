package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {
    // Zwraca zgłoszenia pojazdu
    List<Report> findByVehicleRegistration(String vehicleRegistration);

    // Zwraca wszystkie zgłoszenia od najnowszego
    List<Report> findAllByOrderByCreatedAtDesc();

    // Zwraca zgłoszenia pracownika od najnowszego
    List<Report> findByEmployeeIdOrderByCreatedAtDesc(String employeeId);

    // Zwraca zgłoszenie, jeśli należy do pracownika
    Optional<Report> findByIdAndEmployeeId(Long id, String employeeId);
}
