package com.evfleet.systemzarzadzaniaflotaev.dto;

// Zakończona trasa w historii kierowcy
public record RouteHistoryDto(Long id, String startAddress, String endAddress, Long durationMinutes) {
}
