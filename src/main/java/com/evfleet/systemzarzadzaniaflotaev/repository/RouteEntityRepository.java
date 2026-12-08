package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.dto.SettledRouteRow;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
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

    /**
     * Zwraca zakończone trasy bez rozliczenia.
     *
     * @param status status trasy
     * @return trasy bez rozliczenia
     */
    List<RouteEntity> findByStatusAndSettlementTotalCostPlnIsNull(String status);

    /**
     * Zwraca zakończone trasy o danym czasie pracy w rozliczeniu.
     *
     * @param status status trasy
     * @param workMinutes czas pracy w minutach
     * @return trasy z takim czasem pracy
     */
    List<RouteEntity> findByStatusAndSettlementWorkMinutes(String status, Double workMinutes);

    /**
     * Zwraca rozliczenia tras zakończonych w danym okresie.
     *
     * @param from początek okresu
     * @param to koniec okresu (bez tej chwili)
     * @return wiersze rozliczeń tras
     */
    @Query("""
            select new com.evfleet.systemzarzadzaniaflotaev.dto.SettledRouteRow(
                r.id, r.employeeId, r.vehicleId, r.distanceKm,
                coalesce(r.finishedAt, r.arrivedAt, r.startedAt, r.createdAt),
                r.settlement.distanceKm, r.settlement.energyKWh, r.settlement.publicKWh, r.settlement.depotKWh,
                r.settlement.publicChargingCostPln, r.settlement.depotEnergyCostPln, r.settlement.workMinutes,
                r.settlement.drivingMinutes, r.settlement.chargingMinutes, r.settlement.driverCostPln,
                r.settlement.totalCostPln, size(r.chargingStops))
            from RouteEntity r
            where r.status = 'ZAKONCZONA' and r.settlement.totalCostPln is not null
              and coalesce(r.finishedAt, r.arrivedAt, r.startedAt, r.createdAt) >= :from
              and coalesce(r.finishedAt, r.arrivedAt, r.startedAt, r.createdAt) < :to
            """)
    List<SettledRouteRow> findSettledBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /**
     * Liczy zlecenia utworzone w okresie według statusu.
     *
     * @param from początek okresu
     * @param to koniec okresu (bez tej chwili)
     * @return pary [status, liczba]
     */
    @Query("select r.status, count(r) from RouteEntity r where r.createdAt >= :from and r.createdAt < :to group by r.status")
    List<Object[]> countByStatusCreatedBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
