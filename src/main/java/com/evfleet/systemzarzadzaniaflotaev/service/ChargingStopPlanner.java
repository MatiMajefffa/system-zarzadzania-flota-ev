package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static com.evfleet.systemzarzadzaniaflotaev.service.GeoDistance.haversineKm;

/** Dobiera postoje ładowania na trasie. */
@Component
@RequiredArgsConstructor
public class ChargingStopPlanner {

    /** Model kosztów trasy. */
    private final RouteCostModel costModel;

    /**
     * Zaplanowany postój ładowania.
     *
     * @param station stacja
     * @param distanceFromStartKm odległość od startu w km
     * @param chargeKWh doładowana energia w kWh
     * @param chargingMinutes czas ładowania w minutach
     * @param chargingPowerKW moc ładowania w kW
     * @param arrivalSocPercent stan baterii przy dojeździe w %
     * @param targetSocPercent stan baterii po ładowaniu w %
     * @param pricePerKWh cena za kWh
     * @param costPln koszt ładowania w zł
     */
    public record PlannedStop(ChargingStation station, double distanceFromStartKm, double chargeKWh, double chargingMinutes,
                              double chargingPowerKW, double arrivalSocPercent, double targetSocPercent,
                              double pricePerKWh, double costPln) {
    }

    /**
     * Stacja rozważana jako postój.
     *
     * @param station stacja
     * @param distanceFromStartKm odległość od startu w km
     * @param offsetKm odległość od trasy w km
     * @param power moc ładowania w kW
     */
    private record Candidate(ChargingStation station, double distanceFromStartKm, double offsetKm, double power) {
    }

    /**
     * Wariant postojów z oceną kosztu.
     *
     * @param stops postoje
     * @param score ocena (koszt i czas)
     */
    private record Option(List<PlannedStop> stops, double score) {
    }

    /**
     * Wybiera najtańsze postoje (najwyżej dwa) pozwalające przejechać trasę tam i z powrotem.
     *
     * @param routeLine punkty trasy [długość, szerokość]
     * @param stations stacje w pobliżu trasy
     * @param startEnergyKWh energia na starcie w kWh
     * @param capacityKWh pojemność baterii w kWh
     * @param consumption zużycie energii w kWh/km
     * @param reserveKWh rezerwa energii w kWh
     * @param vehicleMaxPowerKW maksymalna moc ładowania pojazdu w kW
     * @return postoje na ładowanie albo pusty wynik, gdy trasa jest niemożliwa
     */
    public Optional<List<PlannedStop>> plan(List<List<Double>> routeLine, List<ChargingStation> stations,
                                            double startEnergyKWh, double capacityKWh, double consumption, double reserveKWh,
                                            double vehicleMaxPowerKW) {
        double[] kmAlongRoute = cumulativeKm(routeLine);
        double roundTripKm = 2 * kmAlongRoute[kmAlongRoute.length - 1];

        double firstReachKm = (startEnergyKWh - reserveKWh) / consumption;
        if (firstReachKm >= roundTripKm) {
            return Optional.of(List.of());
        }
        double fullChargeReachKm = (capacityKWh - reserveKWh) / consumption;
        // Najbliższy kilometr, z którego da się wrócić do bazy po pełnym ładowaniu
        double lastStopMinKm = roundTripKm - fullChargeReachKm;

        // Pomija zajęte i niedostępne stacje
        List<Candidate> all = stations.stream()
                .filter(station -> Boolean.TRUE.equals(station.getIsAvailable()))
                .map(station -> toCandidate(station, routeLine, kmAlongRoute, vehicleMaxPowerKW))
                .toList();
        List<Candidate> reachable = all.stream()
                .filter(candidate -> candidate.distanceFromStartKm() <= firstReachKm)
                .toList();

        Optional<Option> singleStop = reachable.stream()
                .filter(candidate -> candidate.distanceFromStartKm() >= lastStopMinKm)
                .map(candidate -> evaluate(List.of(candidate), roundTripKm, startEnergyKWh, capacityKWh, consumption, reserveKWh))
                .min(Comparator.comparingDouble(Option::score));
        if (singleStop.isPresent()) {
            return Optional.of(singleStop.get().stops());
        }

        Option bestPair = null;
        for (Candidate first : reachable) {
            for (Candidate second : all) {
                double gapKm = second.distanceFromStartKm() - first.distanceFromStartKm();
                if (gapKm > 0 && gapKm <= fullChargeReachKm && second.distanceFromStartKm() >= lastStopMinKm) {
                    Option option = evaluate(List.of(first, second), roundTripKm, startEnergyKWh, capacityKWh, consumption, reserveKWh);
                    if (bestPair == null || option.score() < bestPair.score()) {
                        bestPair = option;
                    }
                }
            }
        }
        return Optional.ofNullable(bestPair).map(Option::stops);
    }

    /**
     * Liczy koszt wariantu: energia, czas ładowania i zjazd z trasy.
     *
     * @param candidates stacje do sprawdzenia
     * @param roundTripKm dystans tam i z powrotem w km
     * @param startEnergyKWh energia na starcie w kWh
     * @param capacityKWh pojemność baterii w kWh
     * @param consumption zużycie energii w kWh/km
     * @param reserveKWh rezerwa energii w kWh
     * @return wariant postojów albo null
     */
    private Option evaluate(List<Candidate> candidates, double roundTripKm, double startEnergyKWh,
                            double capacityKWh, double consumption, double reserveKWh) {
        List<PlannedStop> stops = withCharging(candidates, roundTripKm, startEnergyKWh, capacityKWh, consumption, reserveKWh);
        double score = 0;
        for (int i = 0; i < stops.size(); i++) {
            PlannedStop stop = stops.get(i);
            double minutes = stop.chargingMinutes() + costModel.detourMinutes(candidates.get(i).offsetKm());
            score += stop.costPln() + costModel.timeCost(minutes);
        }
        return new Option(stops, score);
    }

    /**
     * Wylicza ładowanie na postojach tylko do poziomu potrzebnego na dalszą drogę.
     *
     * @param stops wybrane stacje
     * @param roundTripKm dystans tam i z powrotem w km
     * @param startEnergyKWh energia na starcie w kWh
     * @param capacityKWh pojemność baterii w kWh
     * @param consumption zużycie energii w kWh/km
     * @param reserveKWh rezerwa energii w kWh
     * @return postoje z ilością ładowania
     */
    private List<PlannedStop> withCharging(List<Candidate> stops, double roundTripKm, double startEnergyKWh,
                                           double capacityKWh, double consumption, double reserveKWh) {
        List<PlannedStop> planned = new ArrayList<>();
        double energyKWh = startEnergyKWh;
        double previousKm = 0;

        for (int i = 0; i < stops.size(); i++) {
            Candidate stop = stops.get(i);
            energyKWh -= (stop.distanceFromStartKm() - previousKm) * consumption;

            double nextPointKm = i + 1 < stops.size() ? stops.get(i + 1).distanceFromStartKm() : roundTripKm;
            double neededKWh = (nextPointKm - stop.distanceFromStartKm()) * consumption + reserveKWh;
            double chargeKWh = Math.max(0, neededKWh - energyKWh);
            double minutes = BatterySimulationService.chargingMinutes(energyKWh, energyKWh + chargeKWh, capacityKWh, stop.power());
            double price = costModel.publicPrice(stop.station().getPricePerKWh());

            planned.add(new PlannedStop(stop.station(), stop.distanceFromStartKm(), chargeKWh, minutes, stop.power(),
                    energyKWh / capacityKWh * 100, (energyKWh + chargeKWh) / capacityKWh * 100,
                    price, chargeKWh * price));
            energyKWh += chargeKWh;
            previousKm = stop.distanceFromStartKm();
        }
        return planned;
    }

    /**
     * Przypisuje stacji miejsce na trasie i moc ładowania.
     *
     * @param station stacja
     * @param routeLine punkty trasy [długość, szerokość]
     * @param kmAlongRoute kilometr trasy dla każdego punktu
     * @param vehicleMaxPowerKW maksymalna moc ładowania pojazdu w kW
     * @return kandydat na postój
     */
    private Candidate toCandidate(ChargingStation station, List<List<Double>> routeLine, double[] kmAlongRoute,
                                  double vehicleMaxPowerKW) {
        double stationLon = station.getLocation().getX();
        double stationLat = station.getLocation().getY();

        int nearestIndex = 0;
        double nearestKm = Double.MAX_VALUE;
        for (int i = 0; i < routeLine.size(); i++) {
            double km = haversineKm(stationLon, stationLat, routeLine.get(i).get(0), routeLine.get(i).get(1));
            if (km < nearestKm) {
                nearestKm = km;
                nearestIndex = i;
            }
        }
        return new Candidate(station, kmAlongRoute[nearestIndex], nearestKm,
                BatterySimulationService.getEffectiveChargingPowerKW(station.getPowerKW(), vehicleMaxPowerKW));
    }

    /**
     * Zwraca odległość od startu dla każdego punktu trasy.
     *
     * @param routeLine punkty trasy [długość, szerokość]
     * @return kilometr trasy dla każdego punktu
     */
    private double[] cumulativeKm(List<List<Double>> routeLine) {
        double[] km = new double[routeLine.size()];
        for (int i = 1; i < routeLine.size(); i++) {
            List<Double> previous = routeLine.get(i - 1);
            List<Double> current = routeLine.get(i);
            km[i] = km[i - 1] + haversineKm(previous.get(0), previous.get(1), current.get(0), current.get(1));
        }
        return km;
    }
}
