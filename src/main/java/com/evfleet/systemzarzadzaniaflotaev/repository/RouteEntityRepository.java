package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Repozytorium zleconych tras. */
public interface RouteEntityRepository extends JpaRepository<RouteEntity, Long> {
    /**
     * Zwraca ostatnią trasę kierowcy.
     *
     * @param employeeId ID kierowcy
     * @return ostatnia trasa kierowcy albo pusty wynik
     */
    Optional<RouteEntity> findTopByEmployeeIdOrderByIdDesc(String employeeId);

    /**
     * Zwraca trasy o danych statusach.
     *
     * @param statuses szukane statusy tras
     * @return trasy od najnowszej
     */
    List<RouteEntity> findByStatusInOrderByIdDesc(Collection<String> statuses);

    /**
     * Zwraca 10 ostatnich tras kierowcy o danym statusie.
     *
     * @param employeeId ID kierowcy
     * @param status status trasy
     * @return do 10 ostatnich tras
     */
    List<RouteEntity> findTop10ByEmployeeIdAndStatusOrderByIdDesc(String employeeId, String status);

    /**
     * Sprawdza, czy kierowca ma trasę o danym statusie.
     *
     * @param employeeId ID kierowcy
     * @param statuses szukane statusy tras
     * @return true, jeśli kierowca ma taką trasę
     */
    boolean existsByEmployeeIdAndStatusIn(String employeeId, Collection<String> statuses);

    /**
     * Sprawdza, czy pojazd ma trasę o danym statusie.
     *
     * @param vehicleId ID pojazdu
     * @param statuses szukane statusy tras
     * @return true, jeśli pojazd ma taką trasę
     */
    boolean existsByVehicleIdAndStatusIn(Long vehicleId, Collection<String> statuses);

    /**
     * Zwraca ostatnią trasę pojazdu o danym statusie.
     *
     * @param vehicleId ID pojazdu
     * @param statuses szukane statusy tras
     * @return ostatnia trasa pojazdu albo pusty wynik
     */
    Optional<RouteEntity> findTopByVehicleIdAndStatusInOrderByIdDesc(Long vehicleId, Collection<String> statuses);

    /**
     * Liczy trasy pojazdu o danym statusie.
     *
     * @param vehicleId ID pojazdu
     * @param status status trasy
     * @return liczba tras
     */
    long countByVehicleIdAndStatus(Long vehicleId, String status);
}