package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.RoutePhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RoutePhotoRepository extends JpaRepository<RoutePhoto, Long> {

    // Dane zdjęcia bez pliku
    record PhotoInfo(Long id, String type, LocalDateTime createdAt) {
    }

    // Zwraca zdjęcie trasy danego typu
    Optional<RoutePhoto> findByRouteIdAndType(Long routeId, String type);

    // Zwraca listę zdjęć trasy bez plików
    @Query("select new com.evfleet.systemzarzadzaniaflotaev.repository.RoutePhotoRepository$PhotoInfo(p.id, p.type, p.createdAt) "
            + "from RoutePhoto p where p.routeId = :routeId order by p.createdAt")
    List<PhotoInfo> findInfoByRouteId(Long routeId);
}
