package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repozytorium stacji ładowania z zapytaniami przestrzennymi PostGIS. */
@Repository
public interface ChargingStationRepository extends JpaRepository<ChargingStation, Long> {

    /**
     * Zwraca stacje w promieniu od punktu.
     *
     * @param latitude szerokość geograficzna środka
     * @param longitude długość geograficzna środka
     * @param radiusInMeters promień wyszukiwania w metrach
     * @return stacje w promieniu
     */
    @Query(value = "SELECT * FROM charging_stations cs WHERE ST_DWithin(cs.location::geography, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography, :radiusInMeters)", nativeQuery = true)
    List<ChargingStation> findStationsWithinRadius(
            @Param("latitude") Double latitude,
            @Param("longitude") Double longitude,
            @Param("radiusInMeters") Double radiusInMeters
    );

    /**
     * Zwraca stacje w korytarzu wzdłuż trasy.
     *
     * @param lineWkt linia trasy w formacie WKT
     * @param corridorMeters szerokość korytarza wokół trasy w metrach
     * @return stacje w korytarzu trasy
     */
    @Query(value = "SELECT * FROM charging_stations cs WHERE ST_DWithin(cs.location::geography, ST_GeogFromText(:lineWkt), :corridorMeters)", nativeQuery = true)
    List<ChargingStation> findStationsAlongLine(
            @Param("lineWkt") String lineWkt,
            @Param("corridorMeters") Double corridorMeters
    );

    /**
     * Sprawdza, czy są stacje z danego źródła.
     *
     * @param prefix początek zewnętrznego ID (źródło danych)
     * @return true, jeśli istnieje stacja o takim ID
     */
    boolean existsByExternalIdStartingWith(String prefix);

    /**
     * Zwraca stacje EIPA razem z ich punktami.
     *
     * @return stacje z EIPA razem z punktami ładowania
     */
    @Query("SELECT DISTINCT s FROM ChargingStation s LEFT JOIN FETCH s.eipaPointIds WHERE s.externalId LIKE 'EIPA-%'")
    List<ChargingStation> findEipaStationsWithPoints();
}
