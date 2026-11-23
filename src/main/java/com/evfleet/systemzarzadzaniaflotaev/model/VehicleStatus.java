package com.evfleet.systemzarzadzaniaflotaev.model;

public enum VehicleStatus {
    DOSTEPNY,
    W_TRASIE,
    LADOWANIE,
    SERWIS,
    // Pojazd w bazie z niską baterią, wszystkie ładowarki bazy zajęte; nie bierze udziału w planowaniu tras
    OCZEKUJE_NA_LADOWANIE
}