package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.DriverNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Repozytorium powiadomień dla kierowców. */
public interface DriverNotificationRepository extends JpaRepository<DriverNotification, Long> {

    /**
     * Zwraca powiadomienia kierowcy od najnowszego.
     *
     * @param employeeId ID kierowcy
     * @return powiadomienia od najnowszego
     */
    List<DriverNotification> findByEmployeeIdOrderByCreatedAtDesc(String employeeId);

    /**
     * Zwraca powiadomienie, jeśli należy do kierowcy.
     *
     * @param id ID powiadomienia
     * @param employeeId ID kierowcy
     * @return powiadomienie kierowcy albo pusty wynik
     */
    Optional<DriverNotification> findByIdAndEmployeeId(Long id, String employeeId);
}