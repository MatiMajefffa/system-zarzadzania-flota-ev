package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.RoutePhoto;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RoutePhotoRepository;
import com.evfleet.systemzarzadzaniaflotaev.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

/** Endpointy zdjęć kierowców z tras (/api/routes). */
@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RoutePhotoController {

    /** Maksymalny rozmiar zdjęcia w bajtach. */
    private static final long MAX_PHOTO_BYTES = 10L * 1024 * 1024;

    /** Repozytorium zdjęć. */
    private final RoutePhotoRepository photoRepository;
    /** Repozytorium tras. */
    private final RouteEntityRepository routeRepository;

    /**
     * Zapisuje zdjęcie kierowcy przy odbiorze albo zwrocie pojazdu.
     *
     * @param id ID trasy
     * @param type typ zdjęcia: ODBIOR albo ZWROT
     * @param file plik zdjęcia
     * @return dane zapisanego zdjęcia albo komunikat błędu
     * @throws IOException gdy nie da się odczytać pliku
     */
    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('DRIVER')")
    @Transactional
    public ResponseEntity<?> uploadPhoto(@PathVariable Long id, @RequestParam String type,
                                         @RequestParam MultipartFile file) throws IOException {
        String currentEmployeeId = String.valueOf(SecurityUtils.getCurrentUserId());
        RouteEntity route = routeRepository.findById(id)
                .filter(r -> currentEmployeeId.equals(r.getEmployeeId()))
                .orElse(null);
        if (route == null) {
            return ResponseEntity.notFound().build();
        }
        if (!isAllowedForStatus(type, route.getStatus())) {
            return ResponseEntity.status(409).body("Nie można teraz dodać tego zdjęcia.");
        }
        if (file.isEmpty() || file.getContentType() == null || !file.getContentType().startsWith("image/")) {
            return ResponseEntity.badRequest().body("Plik musi być zdjęciem.");
        }
        if (file.getSize() > MAX_PHOTO_BYTES) {
            return ResponseEntity.badRequest().body("Zdjęcie może mieć najwyżej 10 MB.");
        }

        // Zastępuje wcześniejsze zdjęcie tego samego typu
        RoutePhoto photo = photoRepository.findByRouteIdAndType(id, type).orElseGet(RoutePhoto::new);
        photo.setRouteId(id);
        photo.setType(type);
        photo.setContentType(file.getContentType());
        photo.setData(file.getBytes());
        photo.setCreatedAt(LocalDateTime.now());
        photoRepository.save(photo);
        return ResponseEntity.ok(new RoutePhotoRepository.PhotoInfo(photo.getId(), photo.getType(), photo.getCreatedAt()));
    }

    /**
     * Zwraca listę zdjęć trasy.
     *
     * @param id ID trasy
     * @return dane zdjęć trasy
     */
    @GetMapping("/{id}/photos")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<RoutePhotoRepository.PhotoInfo>> getPhotos(@PathVariable Long id) {
        return ResponseEntity.ok(photoRepository.findInfoByRouteId(id));
    }

    /**
     * Zwraca plik zdjęcia.
     *
     * @param photoId ID zdjęcia
     * @return plik zdjęcia albo 404
     */
    @GetMapping("/photos/{photoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<byte[]> getPhotoFile(@PathVariable Long photoId) {
        return photoRepository.findById(photoId)
                .map(photo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(photo.getContentType()))
                        .body(photo.getData()))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Sprawdza, czy zdjęcie pasuje do etapu trasy.
     *
     * @param type typ zdjęcia
     * @param status status trasy
     * @return true, jeśli zdjęcie można dodać
     */
    private static boolean isAllowedForStatus(String type, String status) {
        if (RoutePhoto.TYPE_PICKUP.equals(type)) {
            return RouteEntity.STATUS_ASSIGNED.equals(status) || RouteEntity.STATUS_IN_PROGRESS.equals(status);
        }
        return RoutePhoto.TYPE_DROPOFF.equals(type) && RouteEntity.STATUS_IN_PROGRESS.equals(status);
    }
}
