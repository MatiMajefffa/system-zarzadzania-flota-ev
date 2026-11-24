package com.evfleet.systemzarzadzaniaflotaev.dto;

/**
 * Zakończona trasa w historii kierowcy.
 *
 * @param id ID trasy
 * @param startAddress adres startowy
 * @param endAddress adres docelowy
 * @param durationMinutes czas jazdy w minutach
 */
public record RouteHistoryDto(Long id, String startAddress, String endAddress, Long durationMinutes) {
}
