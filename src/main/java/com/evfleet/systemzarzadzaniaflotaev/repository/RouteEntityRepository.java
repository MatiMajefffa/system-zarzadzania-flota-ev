package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RouteEntityRepository extends JpaRepository<RouteEntity, Long> {
    // Zwraca ostatnią trasę kierowcy
    Optional<RouteEntity> findTopByEmployeeIdOrderByIdDesc(String employeeId);

    // Zwraca trasy o danych statusach
    List<RouteEntity> findByStatusInOrderByIdDesc(Collection<String> statuses);

    // Zwraca 10 ostatnich tras kierowcy o danym statusie
    List<RouteEntity> findTop10ByEmployeeIdAndStatusOrderByIdDesc(String employeeId, String status);

    // Sprawdza, czy kierowca ma trasę o danym statusie
    boolean existsByEmployeeIdAndStatusIn(String employeeId, Collection<String> statuses);

    // Sprawdza, czy pojazd ma trasę o danym statusie
    boolean existsByVehicleIdAndStatusIn(Long vehicleId, Collection<String> statuses);

    // Zwraca ostatnią trasę pojazdu o danym statusie
    Optional<RouteEntity> findTopByVehicleIdAndStatusInOrderByIdDesc(Long vehicleId, Collection<String> statuses);

    // Liczy trasy pojazdu o danym statusie
    long countByVehicleIdAndStatus(Long vehicleId, String status);
}