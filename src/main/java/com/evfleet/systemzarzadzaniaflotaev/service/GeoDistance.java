package com.evfleet.systemzarzadzaniaflotaev.service;

/** Obliczenia odległości na mapie. */
final class GeoDistance {

    /** Blokuje tworzenie obiektów klasy. */
    private GeoDistance() {
    }

    /**
     * Zwraca odległość między dwoma punktami w km.
     *
     * @param lon1 długość geograficzna punktu 1
     * @param lat1 szerokość geograficzna punktu 1
     * @param lon2 długość geograficzna punktu 2
     * @param lat2 szerokość geograficzna punktu 2
     * @return odległość w km
     */
    static double haversineKm(double lon1, double lat1, double lon2, double lat2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
