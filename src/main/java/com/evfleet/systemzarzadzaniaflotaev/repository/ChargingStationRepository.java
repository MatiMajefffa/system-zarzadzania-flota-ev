package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChargingStationRepository extends JpaRepository<ChargingStation, Long> {

    @Query(value = "SELECT * FROM charging_stations cs WHERE ST_DWithin(cs.location::geography, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography, :radiusInMeters)", nativeQuery = true)
    List<ChargingStation> findStationsWithinRadius(
            @Param("latitude") Double latitude,
            @Param("longitude") Double longitude,
            @Param("radiusInMeters") Double radiusInMeters
    );

    @Query(value = "SELECT * FROM charging_stations cs WHERE ST_DWithin(cs.location::geography, ST_GeogFromText(:lineWkt), :corridorMeters)", nativeQuery = true)
    List<ChargingStation> findStationsAlongLine(
            @Param("lineWkt") String lineWkt,
            @Param("corridorMeters") Double corridorMeters
    );

    boolean existsByExternalIdStartingWith(String prefix);

    // Jedno zapytanie zamiast osobnego dociągania punktów dla każdej stacji
    @Query("SELECT DISTINCT s FROM ChargingStation s LEFT JOIN FETCH s.eipaPointIds WHERE s.externalId LIKE 'EIPA-%'")
    List<ChargingStation> findEipaStationsWithPoints();
}
