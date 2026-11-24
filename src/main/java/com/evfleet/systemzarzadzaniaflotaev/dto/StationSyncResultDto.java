package com.evfleet.systemzarzadzaniaflotaev.dto;

/**
 * Wynik synchronizacji stacji.
 *
 * @param source źródło danych
 * @param stationCount liczba stacji
 * @param message komunikat
 */
public record StationSyncResultDto(String source, int stationCount, String message) {
}
