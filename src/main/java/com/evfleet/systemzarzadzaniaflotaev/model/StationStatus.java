package com.evfleet.systemzarzadzaniaflotaev.model;

/**
 * Status stacji wyliczany z punktów ładowania w danych dynamicznych EIPA.
 */
public enum StationStatus {
    // Co najmniej jeden punkt jest sprawny i wolny
    WOLNA,
    // Punkty są sprawne, ale wszystkie zajęte
    ZAJETA,
    // Żaden punkt nie działa
    NIEDOSTEPNA,
    // Brak danych o statusie, np. stacje testowe albo z OpenChargeMap
    BRAK_DANYCH;

    // Stacja nadaje się na postój, jeśli jest wolna albo nie wiemy nic przeciwnego
    public boolean allowsCharging() {
        return this == WOLNA || this == BRAK_DANYCH;
    }
}
