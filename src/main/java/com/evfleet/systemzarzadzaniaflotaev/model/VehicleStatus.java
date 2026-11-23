package com.evfleet.systemzarzadzaniaflotaev.model;

public enum VehicleStatus {
    DOSTEPNY,
    W_TRASIE,
    LADOWANIE,
    SERWIS,
    // Czeka na wolną ładowarkę w bazie
    OCZEKUJE_NA_LADOWANIE
}