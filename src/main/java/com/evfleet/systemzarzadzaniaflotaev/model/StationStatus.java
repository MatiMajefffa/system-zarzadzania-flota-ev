package com.evfleet.systemzarzadzaniaflotaev.model;

// Status stacji ładowania
public enum StationStatus {
    // Jest wolny punkt
    WOLNA,
    // Wszystkie punkty zajęte
    ZAJETA,
    // Żaden punkt nie działa
    NIEDOSTEPNA,
    // Brak danych o statusie
    BRAK_DANYCH;

    // Sprawdza, czy można zaplanować postój na stacji
    public boolean allowsCharging() {
        return this == WOLNA || this == BRAK_DANYCH;
    }
}
