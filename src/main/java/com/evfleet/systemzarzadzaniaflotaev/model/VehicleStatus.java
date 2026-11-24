package com.evfleet.systemzarzadzaniaflotaev.model;

/** Status pojazdu. */
public enum VehicleStatus {
    /** Dostępny do zlecenia. */
    DOSTEPNY,
    /** W trasie. */
    W_TRASIE,
    /** Ładuje się w bazie. */
    LADOWANIE,
    /** W serwisie. */
    SERWIS,
    /** Czeka na wolną ładowarkę w bazie. */
    OCZEKUJE_NA_LADOWANIE
}