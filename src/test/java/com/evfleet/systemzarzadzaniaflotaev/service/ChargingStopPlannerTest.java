package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import com.evfleet.systemzarzadzaniaflotaev.service.ChargingStopPlanner.PlannedStop;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testy jednostkowe planowania postojów ładowania.
 * Trasa testowa biegnie wzdłuż równoleżnika 50° N (1° długości ≈ 71,5 km).
 */
@DisplayName("ChargingStopPlanner – dobór postojów ładowania")
class ChargingStopPlannerTest {

    /** Pojemność baterii auta testowego [kWh]. */
    private static final double CAPACITY = 60;
    /** Zużycie auta testowego [kWh/km]. */
    private static final double CONSUMPTION = 0.2;
    /** Rezerwa baterii [kWh]. */
    private static final double RESERVE = 6;
    /** Maksymalna moc ładowania auta [kW]. */
    private static final double VEHICLE_POWER = 100;

    /** Fabryka punktów w układzie WGS84. */
    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);

    /** Planer z modelem kosztu jak w konfiguracji aplikacji. */
    private final ChargingStopPlanner planner = new ChargingStopPlanner(new RouteCostModel(0.90, 2.40, 60, 20, 2.0));

    /**
     * Tworzy trasę z punktami co 0,05° długości geograficznej.
     *
     * @param fromLon początek trasy
     * @param toLon koniec trasy
     * @return punkty trasy [lon, lat]
     */
    private static List<List<Double>> route(double fromLon, double toLon) {
        List<List<Double>> line = new ArrayList<>();
        for (double lon = fromLon; lon <= toLon + 1e-9; lon += 0.05) {
            line.add(List.of(lon, 50.0));
        }
        return line;
    }

    /**
     * Tworzy stację ładowania.
     *
     * @param name nazwa
     * @param lon długość geograficzna
     * @param powerKW moc
     * @param price cena [zł/kWh]
     * @param available czy dostępna
     * @return stacja
     */
    private static ChargingStation station(String name, double lon, double powerKW, Double price, boolean available) {
        ChargingStation station = new ChargingStation();
        station.setName(name);
        station.setLocation(GEOMETRY.createPoint(new Coordinate(lon, 50.0)));
        station.setPowerKW(powerKW);
        station.setPricePerKWh(price);
        station.setIsAvailable(available);
        return station;
    }

    /**
     * Uruchamia planer dla auta testowego.
     *
     * @param line trasa
     * @param stations stacje
     * @param startKWh energia na starcie
     * @return wynik planowania
     */
    private Optional<List<PlannedStop>> plan(List<List<Double>> line, List<ChargingStation> stations, double startKWh) {
        return planner.plan(line, stations, startKWh, CAPACITY, CONSUMPTION, RESERVE, VEHICLE_POWER);
    }

    /** Sprawdza, że krótka trasa nie wymaga ładowania. */
    @Test
    @DisplayName("T-PLN-01: trasa w zasięgu (≈36 km w jedną stronę) → brak postojów")
    void shortRouteNeedsNoStops() {
        Optional<List<PlannedStop>> result = plan(route(18.0, 18.5), List.of(station("A", 18.2, 50, 2.0, true)), CAPACITY);
        assertThat(result).hasValueSatisfying(stops -> assertThat(stops).isEmpty());
    }

    /** Sprawdza wyznaczenie jednego postoju na trasie dłuższej niż zasięg. */
    @Test
    @DisplayName("T-PLN-02: trasa ≈143 km (tam i z powrotem 286 km > zasięg 270 km) → 1 postój")
    void longRouteGetsOneStop() {
        Optional<List<PlannedStop>> result = plan(route(18.0, 20.0), List.of(station("A", 19.0, 50, 2.0, true)), CAPACITY);

        assertThat(result).isPresent();
        List<PlannedStop> stops = result.get();
        assertThat(stops).hasSize(1);
        PlannedStop stop = stops.getFirst();
        assertThat(stop.station().getName()).isEqualTo("A");
        assertThat(stop.chargeKWh()).isPositive();
        // Po ładowaniu energii starcza na resztę drogi z rezerwą
        double remainingKm = 2 * 143.0 - stop.distanceFromStartKm();
        double energyAfterStop = stop.targetSocPercent() / 100 * CAPACITY;
        assertThat(energyAfterStop).isGreaterThanOrEqualTo(remainingKm * CONSUMPTION + RESERVE - 1.0);
        assertThat(stop.targetSocPercent()).isLessThanOrEqualTo(100);
    }

    /** Sprawdza, że niedostępna stacja jest pomijana. */
    @Test
    @DisplayName("T-PLN-03: jedyna stacja niedostępna → brak planu")
    void unavailableStationIsSkipped() {
        Optional<List<PlannedStop>> result = plan(route(18.0, 20.0), List.of(station("A", 19.0, 50, 2.0, false)), CAPACITY);
        assertThat(result).isEmpty();
    }

    /** Sprawdza, że stacja poza zasięgiem nie zostanie wybrana. */
    @Test
    @DisplayName("T-PLN-04: stacja poza zasięgiem auta (20 kWh na starcie) → brak planu")
    void stationOutOfReach() {
        Optional<List<PlannedStop>> result = plan(route(18.0, 20.0), List.of(station("A", 19.5, 50, 2.0, true)), 20);
        assertThat(result).isEmpty();
    }

    /** Sprawdza wybór tańszej z dwóch podobnych stacji. */
    @Test
    @DisplayName("T-PLN-05: z dwóch podobnych stacji wybierana jest tańsza")
    void cheaperStationWins() {
        List<ChargingStation> stations = List.of(
                station("Droga", 19.0, 50, 3.00, true),
                station("Tania", 19.05, 50, 1.50, true));
        Optional<List<PlannedStop>> result = plan(route(18.0, 20.0), stations, CAPACITY);
        assertThat(result).hasValueSatisfying(stops -> {
            assertThat(stops).hasSize(1);
            assertThat(stops.getFirst().station().getName()).isEqualTo("Tania");
            assertThat(stops.getFirst().pricePerKWh()).isEqualTo(1.50);
        });
    }

    /** Sprawdza, że moc ładowania jest ograniczona mocą pojazdu. */
    @Test
    @DisplayName("T-PLN-06: stacja 300 kW, auto 100 kW → ładowanie 100 kW")
    void chargingPowerLimitedByVehicle() {
        Optional<List<PlannedStop>> result = plan(route(18.0, 20.0), List.of(station("HPC", 19.0, 300, 2.0, true)), CAPACITY);
        assertThat(result).hasValueSatisfying(stops -> assertThat(stops.getFirst().chargingPowerKW()).isEqualTo(100.0));
    }

    /** Sprawdza plan z dwoma postojami, gdy jeden nie wystarcza. */
    @Test
    @DisplayName("T-PLN-07: niski stan baterii (30 kWh) na trasie ≈214 km → 2 postoje w kolejności trasy")
    void twoStopsWhenOneIsNotEnough() {
        List<ChargingStation> stations = List.of(
                station("Pierwsza", 19.5, 50, 2.0, true),
                station("Druga", 20.8, 50, 2.0, true));
        Optional<List<PlannedStop>> result = plan(route(18.0, 21.0), stations, 30);

        assertThat(result).hasValueSatisfying(stops -> {
            assertThat(stops).extracting(stop -> stop.station().getName()).containsExactly("Pierwsza", "Druga");
            assertThat(stops.get(0).distanceFromStartKm()).isLessThan(stops.get(1).distanceFromStartKm());
            // Na żadnym postoju bateria nie spada poniżej rezerwy
            stops.forEach(stop -> assertThat(stop.arrivalSocPercent()).isGreaterThanOrEqualTo(RESERVE / CAPACITY * 100 - 1));
        });
    }

    /** Sprawdza, że koszt postoju to energia razy cena. */
    @Test
    @DisplayName("T-PLN-08: koszt postoju = doładowana energia × cena stacji")
    void stopCostIsEnergyTimesPrice() {
        Optional<List<PlannedStop>> result = plan(route(18.0, 20.0), List.of(station("A", 19.0, 50, 2.0, true)), CAPACITY);
        assertThat(result).hasValueSatisfying(stops -> {
            PlannedStop stop = stops.getFirst();
            assertThat(stop.costPln()).isEqualTo(stop.chargeKWh() * 2.0);
        });
    }
}
