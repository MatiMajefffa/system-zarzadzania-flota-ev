package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static com.evfleet.systemzarzadzaniaflotaev.service.GeoDistance.haversineKm;

@Component
@RequiredArgsConstructor
public class ChargingStopPlanner {

    private final RouteCostModel costModel;

    /**
     * @param chargingPowerKW    moc ładowania na postoju: mniejsza z mocy stacji i pojazdu
     * @param arrivalSocPercent  poziom baterii po dojechaniu do stacji
     * @param targetSocPercent   poziom baterii po ładowaniu: tylko tyle, ile trzeba do następnego punktu z rezerwą
     * @param pricePerKWh        cena za kWh użyta w koszcie (z EIPA albo domyślna)
     * @param costPln            koszt energii pobranej na postoju
     */
    public record PlannedStop(ChargingStation station, double distanceFromStartKm, double chargeKWh, double chargingMinutes,
                              double chargingPowerKW, double arrivalSocPercent, double targetSocPercent,
                              double pricePerKWh, double costPln) {
    }

    private record Candidate(ChargingStation station, double distanceFromStartKm, double offsetKm, double power) {
    }

    // Wariant postojów z oceną: koszt energii + czas ładowania i zjazdu z trasy przeliczony na złotówki
    private record Option(List<PlannedStop> stops, double score) {
    }

    /**
     * Szuka najmniejszej liczby postojów (0, potem 1, potem 2), a spośród wariantów z tą samą liczbą
     * wybiera najtańszy: liczy się cena energii na stacji, czas ładowania (z krzywą ładowania) i zjazd z trasy.
     *
     * @param routeLine          punkty trasy do celu jako [długość, szerokość]
     * @param vehicleMaxPowerKW  największa moc ładowania, jaką przyjmuje pojazd
     * @return przystanki w kolejności jazdy (pusta lista = ładowanie niepotrzebne)
     *         albo Optional.empty(), gdy nie da się przejechać trasy z maksymalnie dwoma postojami
     *         na dostępnych stacjach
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
        // Z ostatniego przystanku pojazd musi dojechać do celu i wrócić do bazy
        double lastStopMinKm = roundTripKm - fullChargeReachKm;

        // Zajęte i niedostępne stacje (wg statusu z EIPA) nie są brane pod uwagę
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

    // Na każdym postoju ładujemy tylko tyle, ile trzeba do następnego punktu z zachowaniem rezerwy.
    // Na ostatnim postoju "następny punkt" to powrót do bazy, więc pojazd nie ładuje się niepotrzebnie do 100%.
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

    // Stacja zajmuje na trasie miejsce najbliższego jej punktu trasy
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
