package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.RouteResponseDto;
import com.evfleet.systemzarzadzaniaflotaev.exception.RouteNotFeasibleException;
import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingStationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Planuje trasy i wybiera najtańszy pojazd. */
@Service
@RequiredArgsConstructor
public class RoutePlanningService {

    /** Szerokość korytarza stacji wzdłuż trasy [m]. */
    private static final double STATION_CORRIDOR_METERS = 5000;
    /** Maksymalna liczba punktów trasy w zapytaniu o stacje. */
    private static final int MAX_ROUTE_POINTS_IN_QUERY = 500;

    /** Serwis tras OSRM. */
    private final RouteService routeService;
    /** Repozytorium pojazdów. */
    private final VehicleRepository vehicleRepository;
    /** Repozytorium stacji. */
    private final ChargingStationRepository stationRepository;
    /** Serwis symulacji baterii. */
    private final BatterySimulationService batterySimulationService;
    /** Planer postojów. */
    private final ChargingStopPlanner chargingStopPlanner;
    /** Model kosztów. */
    private final RouteCostModel costModel;

    /**
     * Dane trasy wspólne dla porównywanych pojazdów.
     *
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @param temperature temperatura w °C
     * @param directRoute trasa bez postojów
     * @param stationsOnRoute stacje wzdłuż trasy
     * @param speedFactor mnożnik zużycia od prędkości
     */
    private record RouteContext(double startLon, double startLat, double endLon, double endLat, double temperature,
                                RouteResponseDto.Route directRoute, List<ChargingStation> stationsOnRoute, double speedFactor) {
    }

    /**
     * Planuje trasę dla wskazanego pojazdu.
     *
     * @param vehicleId ID pojazdu
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @param temperature temperatura w °C
     * @return plan trasy
     */
    public RoutePlanResult planRoute(Long vehicleId, double startLon, double startLat, double endLon, double endLat, double temperature) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new RuntimeException("Nie znaleziono pojazdu"));
        return planForVehicle(vehicle, buildContext(startLon, startLat, endLon, endLat, temperature));
    }

    /**
     * Planuje trasę dla każdego kandydata i wybiera najtańszy pojazd.
     *
     * @param candidates pojazdy do porównania
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @param temperature temperatura w °C
     * @return plan trasy najtańszym pojazdem
     */
    public RoutePlanResult planCheapestVehicle(List<Vehicle> candidates, double startLon, double startLat,
                                               double endLon, double endLat, double temperature) {
        RouteContext context = buildContext(startLon, startLat, endLon, endLat, temperature);

        List<RoutePlanResult> feasible = new ArrayList<>();
        List<VehicleOption> rejected = new ArrayList<>();
        for (Vehicle vehicle : candidates) {
            try {
                feasible.add(planForVehicle(vehicle, context));
            } catch (RouteNotFeasibleException e) {
                rejected.add(VehicleOption.rejected(vehicle, "nie przejedzie trasy z maks. dwoma postojami ładowania"));
            }
        }

        if (feasible.isEmpty()) {
            throw new RouteNotFeasibleException("Żaden z " + candidates.size()
                    + " dostępnych pojazdów nie przejedzie tej trasy tam i z powrotem (maks. dwa postoje na dostępnych stacjach).");
        }

        feasible.sort(Comparator.comparingDouble(result -> result.getCost().totalPln()));
        RoutePlanResult best = feasible.get(0);

        List<VehicleOption> options = new ArrayList<>(feasible.stream().map(VehicleOption::from).toList());
        options.addAll(rejected);
        best.setAlternatives(options);
        best.setSelectionReason(describeChoice(best, feasible, rejected.size()));
        return best;
    }

    /**
     * Wyznacza trasę bezpośrednią, stacje w korytarzu i mnożnik prędkości.
     *
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @param temperature temperatura w °C
     * @return wspólne dane trasy
     */
    private RouteContext buildContext(double startLon, double startLat, double endLon, double endLat, double temperature) {
        RouteResponseDto.Route directRoute = routeService.getTimedRouteThroughPoints(
                List.of(new double[]{startLon, startLat}, new double[]{endLon, endLat}));
        List<ChargingStation> stations = stationRepository.findStationsAlongLine(
                toWkt(directRoute.getGeometry().getCoordinates()), STATION_CORRIDOR_METERS);
        return new RouteContext(startLon, startLat, endLon, endLat, temperature, directRoute, stations,
                BatterySimulationService.getRouteSpeedFactor(directRoute));
    }

    /**
     * Planuje trasę, postoje i koszt dla pojazdu.
     *
     * @param vehicle pojazd
     * @param context wspólne dane trasy
     * @return plan trasy dla pojazdu
     */
    private RoutePlanResult planForVehicle(Vehicle vehicle, RouteContext context) {
        double consumption = batterySimulationService.getConsumption(vehicle, context.temperature()) * context.speedFactor();
        double capacityKWh = vehicle.getBatteryCapacityKWh();
        double currentEnergyKWh = vehicle.getStateOfCharge() / 100.0 * capacityKWh;
        double reserveKWh = BatterySimulationService.RESERVE_PERCENT / 100.0 * capacityKWh;

        List<ChargingStopPlanner.PlannedStop> stops = chargingStopPlanner
                .plan(context.directRoute().getGeometry().getCoordinates(), context.stationsOnRoute(),
                        currentEnergyKWh, capacityKWh, consumption, reserveKWh,
                        BatterySimulationService.getMaxChargingPowerKW(vehicle))
                .orElseThrow(() -> new RouteNotFeasibleException(
                        "Pojazd " + vehicle.getRegistrationNumber() + " nie przejedzie tej trasy tam i z powrotem: "
                                + "brak dostępnych stacji ładowania dla maksymalnie dwóch postojów."));

        RouteResponseDto.Route finalRoute = stops.isEmpty() ? context.directRoute()
                : routeThroughStops(stops, context.startLon(), context.startLat(), context.endLon(), context.endLat());
        double drivingMinutes = finalRoute.getDuration() / 60.0;
        double chargingMinutes = stops.stream().mapToDouble(ChargingStopPlanner.PlannedStop::chargingMinutes).sum();

        RoutePlanResult result = new RoutePlanResult();
        result.setAssignedVehicleId(vehicle.getId());
        result.setVehicleRegistrationNumber(vehicle.getRegistrationNumber());
        result.setVehicleModel(vehicle.getModel());
        result.setReturnBaseName(vehicle.getCurrentBase());
        result.setTemperatureC(context.temperature());
        result.setConsumptionKWhPerKm(consumption);
        result.setCurrentRangeKm(currentEnergyKWh / consumption);
        result.setTotalDistanceKm(finalRoute.getDistance() / 1000.0);
        result.setDrivingMinutes(drivingMinutes);
        result.setChargingMinutes(chargingMinutes);
        // Czas dojazdu: jazda i ładowanie
        result.setTotalDurationMinutes(drivingMinutes + chargingMinutes);
        result.setRouteCoordinates(finalRoute.getGeometry().getCoordinates());
        result.setRequiresChargingStop(!stops.isEmpty());
        result.setChargingStops(stops.stream().map(this::toChargingStop).toList());

        // Dystans tam i z powrotem
        double roundTripKm = (finalRoute.getDistance() + context.directRoute().getDistance()) / 1000.0;
        result.setCost(calculateCost(vehicle, roundTripKm * consumption, currentEnergyKWh, stops, drivingMinutes + chargingMinutes));
        return result;
    }

    /**
     * Liczy koszt trasy i jego składniki.
     *
     * @param vehicle pojazd
     * @param roundTripKWh energia na całą trasę w kWh
     * @param startEnergyKWh energia na starcie w kWh
     * @param stops postoje na ładowanie
     * @param tripMinutes czas trasy w minutach
     * @return koszt trasy
     */
    private RouteCost calculateCost(Vehicle vehicle, double roundTripKWh, double startEnergyKWh,
                                    List<ChargingStopPlanner.PlannedStop> stops, double tripMinutes) {
        double publicKWh = stops.stream().mapToDouble(ChargingStopPlanner.PlannedStop::chargeKWh).sum();
        double publicCost = stops.stream().mapToDouble(ChargingStopPlanner.PlannedStop::costPln).sum();
        // Energia do uzupełnienia w bazie
        double depotKWh = Math.max(0, roundTripKWh - publicKWh);
        double depotCost = depotKWh * costModel.getDepotEnergyPrice();
        double timeCost = costModel.timeCost(tripMinutes);
        double finalSoc = Math.max(0, (startEnergyKWh - roundTripKWh + publicKWh) / vehicle.getBatteryCapacityKWh() * 100);
        double lowSocPenalty = costModel.lowSocPenalty(finalSoc);

        return new RouteCost(depotKWh, depotCost, publicKWh, publicCost, timeCost, finalSoc, lowSocPenalty,
                depotCost + publicCost + timeCost + lowSocPenalty);
    }

    /**
     * Tworzy opis wyboru pojazdu dla menedżera.
     *
     * @param best wybrany plan
     * @param feasible plany możliwe do przejechania
     * @param rejectedCount liczba odrzuconych pojazdów
     * @return uzasadnienie wyboru
     */
    private String describeChoice(RoutePlanResult best, List<RoutePlanResult> feasible, int rejectedCount) {
        RouteCost cost = best.getCost();
        StringBuilder reason = new StringBuilder(String.format(Locale.forLanguageTag("pl"),
                "Wybrano %s (%s): najniższy łączny koszt %.2f zł spośród %d pojazdów, które przejadą trasę. ",
                best.getVehicleRegistrationNumber(), best.getVehicleModel(), cost.totalPln(), feasible.size()));

        if (best.getChargingStops().isEmpty()) {
            reason.append("Jedzie bez ładowania po drodze");
        } else {
            reason.append(String.format(Locale.forLanguageTag("pl"), "Ładuje po drodze %.1f kWh (%.0f min)",
                    cost.publicKWh(), best.getChargingMinutes()));
        }
        reason.append(String.format(Locale.forLanguageTag("pl"), " i wraca do bazy z %.0f%% baterii.", cost.finalSocPercent()));

        if (feasible.size() > 1) {
            RoutePlanResult next = feasible.get(1);
            reason.append(String.format(Locale.forLanguageTag("pl"), " Następny w kolejności: %s, %.2f zł (o %.2f zł drożej).",
                    next.getVehicleRegistrationNumber(), next.getCost().totalPln(), next.getCost().totalPln() - cost.totalPln()));
        }
        if (rejectedCount > 0) {
            reason.append(" Pominięto pojazdy bez wystarczającego zasięgu: ").append(rejectedCount).append('.');
        }
        return reason.toString();
    }

    /**
     * Wyznacza trasę przez postoje ładowania.
     *
     * @param stops postoje na ładowanie
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @return trasa przez postoje
     */
    private RouteResponseDto.Route routeThroughStops(List<ChargingStopPlanner.PlannedStop> stops,
                                                     double startLon, double startLat, double endLon, double endLat) {
        List<double[]> points = new ArrayList<>();
        points.add(new double[]{startLon, startLat});
        stops.forEach(stop -> points.add(new double[]{stop.station().getLocation().getX(), stop.station().getLocation().getY()}));
        points.add(new double[]{endLon, endLat});
        return routeService.getRouteThroughPoints(points);
    }

    /**
     * Zamienia postój na dane dla frontendu.
     *
     * @param stop zaplanowany postój
     * @return postój dla frontendu
     */
    private ChargingStop toChargingStop(ChargingStopPlanner.PlannedStop stop) {
        ChargingStation station = stop.station();
        return new ChargingStop(station.getName(), station.getLocation().getY(), station.getLocation().getX(),
                station.getPowerKW(), stop.chargingPowerKW(), stop.distanceFromStartKm(), stop.chargeKWh(), stop.chargingMinutes(),
                stop.arrivalSocPercent(), stop.targetSocPercent(), stop.pricePerKWh(), stop.costPln());
    }

    /**
     * Zamienia trasę na tekst WKT, co n-ty punkt.
     *
     * @param line punkty trasy [długość, szerokość]
     * @return linia w formacie WKT
     */
    private String toWkt(List<List<Double>> line) {
        int step = Math.max(1, line.size() / MAX_ROUTE_POINTS_IN_QUERY);
        String points = IntStream.range(0, line.size())
                .filter(i -> i % step == 0 || i == line.size() - 1)
                .mapToObj(i -> String.format(Locale.US, "%.6f %.6f", line.get(i).get(0), line.get(i).get(1)))
                .collect(Collectors.joining(","));
        return "LINESTRING(" + points + ")";
    }

    /**
     * Postój ładowania w wyniku planowania.
     *
     * @param name nazwa stacji
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @param powerKW moc stacji w kW
     * @param chargingPowerKW moc ładowania w kW
     * @param distanceFromStartKm odległość od startu w km
     * @param chargeKWh doładowana energia w kWh
     * @param chargingMinutes czas ładowania w minutach
     * @param arrivalSocPercent stan baterii przy dojeździe w %
     * @param targetSocPercent stan baterii po ładowaniu w %
     * @param pricePerKWh cena za kWh
     * @param costPln koszt ładowania w zł
     */
    public record ChargingStop(String name, double latitude, double longitude, double powerKW, double chargingPowerKW,
                               double distanceFromStartKm, double chargeKWh, double chargingMinutes,
                               double arrivalSocPercent, double targetSocPercent, double pricePerKWh, double costPln) {
    }

    /**
     * Składniki kosztu trasy [zł].
     *
     * @param depotKWh energia z bazy w kWh
     * @param depotEnergyCostPln koszt energii z bazy w zł
     * @param publicKWh energia ze stacji publicznych w kWh
     * @param publicChargingCostPln koszt ładowania publicznego w zł
     * @param timeCostPln koszt czasu kierowcy w zł
     * @param finalSocPercent stan baterii po powrocie w %
     * @param lowSocPenaltyPln kara za niski stan baterii w zł
     * @param totalPln koszt całkowity w zł
     */
    public record RouteCost(double depotKWh, double depotEnergyCostPln, double publicKWh, double publicChargingCostPln,
                            double timeCostPln, double finalSocPercent, double lowSocPenaltyPln, double totalPln) {
    }

    /**
     * Pojazd w porównaniu kandydatów.
     *
     * @param vehicleId ID pojazdu
     * @param registrationNumber numer rejestracyjny
     * @param model model
     * @param feasible czy pojazd przejedzie trasę
     * @param totalCostPln koszt całkowity w zł
     * @param totalDurationMinutes czas trasy w minutach
     * @param chargingStops liczba postojów
     * @param finalSocPercent stan baterii po powrocie w %
     * @param note uwaga
     */
    public record VehicleOption(Long vehicleId, String registrationNumber, String model, boolean feasible,
                                Double totalCostPln, Double totalDurationMinutes, Integer chargingStops,
                                Double finalSocPercent, String note) {

        /**
         * Tworzy wpis porównania z wyniku planowania.
         *
         * @param result plan trasy
         * @return wariant pojazdu
         */
        static VehicleOption from(RoutePlanResult result) {
            return new VehicleOption(result.getAssignedVehicleId(), result.getVehicleRegistrationNumber(), result.getVehicleModel(),
                    true, result.getCost().totalPln(), result.getTotalDurationMinutes(), result.getChargingStops().size(),
                    result.getCost().finalSocPercent(), null);
        }

        /**
         * Tworzy wpis dla pojazdu, który nie przejedzie trasy.
         *
         * @param vehicle pojazd
         * @param note powód odrzucenia
         * @return odrzucony wariant
         */
        static VehicleOption rejected(Vehicle vehicle, String note) {
            return new VehicleOption(vehicle.getId(), vehicle.getRegistrationNumber(), vehicle.getModel(),
                    false, null, null, null, null, note);
        }
    }

    /** Wynik planowania trasy. */
    @lombok.Getter @lombok.Setter
    public static class RoutePlanResult {
        /** ID pojazdu. */
        private Long assignedVehicleId;
        /** Numer rejestracyjny. */
        private String vehicleRegistrationNumber;
        /** Model pojazdu. */
        private String vehicleModel;
        /** Baza powrotu. */
        private String returnBaseName;
        /** Dystans całkowity w km. */
        private double totalDistanceKm;
        /** Czas jazdy w minutach. */
        private double drivingMinutes;
        /** Czas ładowania w minutach. */
        private double chargingMinutes;
        /** Czas całkowity w minutach. */
        private double totalDurationMinutes;
        /** Zasięg pojazdu w km. */
        private double currentRangeKm;
        /** Czy potrzebny jest postój na ładowanie. */
        private boolean requiresChargingStop;
        /** Punkty trasy [długość, szerokość]. */
        private List<List<Double>> routeCoordinates;
        /** Postoje na ładowanie. */
        private List<ChargingStop> chargingStops;
        /** Temperatura w °C. */
        private double temperatureC;
        /** Zużycie w kWh/km. */
        private double consumptionKWhPerKm;
        /** Koszt trasy. */
        private RouteCost cost;
        /** Uzupełniane przy automatycznym wyborze pojazdu. */
        private String selectionReason;
        /** Inne sprawdzone pojazdy. */
        private List<VehicleOption> alternatives;

        /**
         * Zwraca energię potrzebną na trasę do celu.
         *
         * @return potrzebna energia w kWh
         */
        public double getEnergyRequiredKWh() {
            return totalDistanceKm * consumptionKWhPerKm;
        }

        /**
         * Zwraca dystans trasy.
         *
         * @return dystans w km
         */
        public double getDistanceKm() {
            return totalDistanceKm;
        }

        /**
         * Zwraca zasięg pojazdu.
         *
         * @return zasięg pojazdu w km
         */
        public double getVehicleRangeKm() {
            return currentRangeKm;
        }
    }
}
