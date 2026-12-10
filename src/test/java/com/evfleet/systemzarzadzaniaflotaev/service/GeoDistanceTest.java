package com.evfleet.systemzarzadzaniaflotaev.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Testy jednostkowe obliczania odległości między punktami na mapie. */
@DisplayName("GeoDistance – odległość po kuli ziemskiej")
class GeoDistanceTest {

    /** Sprawdza, że odległość punktu od samego siebie wynosi zero. */
    @Test
    @DisplayName("T-GEO-01: odległość punktu od siebie = 0 km")
    void samePointHasZeroDistance() {
        assertThat(GeoDistance.haversineKm(19.0238, 50.2649, 19.0238, 50.2649)).isEqualTo(0.0);
    }

    /** Sprawdza odległość Katowice – Gliwice w linii prostej. */
    @Test
    @DisplayName("T-GEO-02: Katowice – Gliwice ≈ 25 km")
    void katowiceToGliwice() {
        double km = GeoDistance.haversineKm(19.0238, 50.2649, 18.6766, 50.2945);
        assertThat(km).isCloseTo(24.9, within(0.5));
    }

    /** Sprawdza, że jeden stopień szerokości geograficznej to około 111 km. */
    @Test
    @DisplayName("T-GEO-03: 1° szerokości geograficznej ≈ 111,2 km")
    void oneDegreeOfLatitude() {
        assertThat(GeoDistance.haversineKm(19.0, 50.0, 19.0, 51.0)).isCloseTo(111.19, within(0.1));
    }

    /** Sprawdza, że odległość nie zależy od kierunku. */
    @Test
    @DisplayName("T-GEO-04: odległość A→B = B→A")
    void distanceIsSymmetric() {
        double there = GeoDistance.haversineKm(19.0238, 50.2649, 19.1203, 50.8118);
        double back = GeoDistance.haversineKm(19.1203, 50.8118, 19.0238, 50.2649);
        assertThat(there).isCloseTo(back, within(1e-9));
    }
}
