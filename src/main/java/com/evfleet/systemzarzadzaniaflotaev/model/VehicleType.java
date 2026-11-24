package com.evfleet.systemzarzadzaniaflotaev.model;

/** Typ pojazdu według przewożonego ładunku. */
public enum VehicleType {
    /** Samochód osobowy. */
    OSOBOWY("Przewóz osób / VIP"),
    /** Mały samochód dostawczy. */
    MALY_DOSTAWCZAK("Przewóz małych paczek"),
    /** Duży samochód dostawczy. */
    DUZY_DOSTAWCZAK("Przewóz dużych paczek (duża paka)");

    /** Nazwa wyświetlana. */
    private final String displayName;

    /**
     * Tworzy typ z nazwą wyświetlaną.
     *
     * @param displayName nazwa wyświetlana
     */
    VehicleType(String displayName) {
        this.displayName = displayName;
    }

    /**
     * Zwraca nazwę wyświetlaną typu.
     *
     * @return nazwa wyświetlana
     */
    public String getDisplayName() {
        return displayName;
    }
}
