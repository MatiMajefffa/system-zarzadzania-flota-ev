package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.RoutePhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Repozytorium zdjęć kierowców z tras. */
public interface RoutePhotoRepository extends JpaRepository<RoutePhoto, Long> {

    /**
     * Dane zdjęcia bez pliku.
     *
     * @param id ID zdjęcia
     * @param type typ zdjęcia: ODBIOR albo ZWROT
     * @param createdAt data wykonania zdjęcia
     */
    record PhotoInfo(Long id, String type, LocalDateTime createdAt) {
    }

    /**
     * Zwraca zdjęcie trasy danego typu.
     *
     * @param routeId ID trasy
     * @param type typ zdjęcia
     * @return zdjęcie albo pusty wynik
     */
    Optional<RoutePhoto> findByRouteIdAndType(Long routeId, String type);

    /**
     * Zwraca listę zdjęć trasy bez plików.
     *
     * @param routeId ID trasy
     * @return dane zdjęć od najstarszego
     */
    @Query("select new com.evfleet.systemzarzadzaniaflotaev.repository.RoutePhotoRepository$PhotoInfo(p.id, p.type, p.createdAt) "
            + "from RoutePhoto p where p.routeId = :routeId order by p.createdAt")
    List<PhotoInfo> findInfoByRouteId(Long routeId);
}
