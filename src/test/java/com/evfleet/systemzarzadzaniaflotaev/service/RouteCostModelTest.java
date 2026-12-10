package com.evfleet.systemzarzadzaniaflotaev.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Testy jednostkowe modelu kosztu trasy (parametry jak w application.properties). */
@DisplayName("RouteCostModel – składniki kosztu trasy")
class RouteCostModelTest {

    /** Model kosztu: baza 0,90 zł/kWh, stacja 2,40 zł/kWh, kierowca 60 zł/h, kara 2 zł za każdy % poniżej 20%. */
    private final RouteCostModel model = new RouteCostModel(0.90, 2.40, 60, 20, 2.0);

    /** Sprawdza użycie ceny domyślnej, gdy stacja nie podaje ceny. */
    @Test
    @DisplayName("T-KOS-01: brak ceny stacji → cena domyślna 2,40 zł/kWh")
    void missingStationPriceUsesDefault() {
        assertThat(model.publicPrice(null)).isEqualTo(2.40);
        assertThat(model.publicPrice(0.0)).isEqualTo(2.40);
    }

    /** Sprawdza użycie ceny podanej przez stację. */
    @Test
    @DisplayName("T-KOS-02: cena stacji jest używana, gdy jest podana")
    void stationPriceIsUsed() {
        assertThat(model.publicPrice(1.89)).isEqualTo(1.89);
    }

    /** Sprawdza czas zjazdu do stacji oddalonej od trasy. */
    @Test
    @DisplayName("T-KOS-03: zjazd 2 km od trasy = 6 min (tam i z powrotem przy 40 km/h)")
    void detourMinutes() {
        assertThat(model.detourMinutes(2)).isCloseTo(6.0, within(1e-9));
        assertThat(model.detourMinutes(0)).isEqualTo(0.0);
    }

    /** Sprawdza koszt czasu pracy kierowcy. */
    @Test
    @DisplayName("T-KOS-04: 30 min pracy kierowcy = 30 zł")
    void timeCost() {
        assertThat(model.timeCost(30)).isCloseTo(30.0, within(1e-9));
    }

    /** Sprawdza brak kary, gdy auto wraca z baterią na progu lub powyżej. */
    @Test
    @DisplayName("T-KOS-05: SoC ≥ 20% na powrocie → brak kary")
    void noPenaltyAboveThreshold() {
        assertThat(model.lowSocPenalty(20)).isEqualTo(0.0);
        assertThat(model.lowSocPenalty(65)).isEqualTo(0.0);
    }

    /** Sprawdza karę rosnącą liniowo poniżej progu. */
    @Test
    @DisplayName("T-KOS-06: SoC 15% na powrocie → kara 10 zł")
    void penaltyBelowThreshold() {
        assertThat(model.lowSocPenalty(15)).isCloseTo(10.0, within(1e-9));
        assertThat(model.lowSocPenalty(5)).isCloseTo(30.0, within(1e-9));
    }
}
