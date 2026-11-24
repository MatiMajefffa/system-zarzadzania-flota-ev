package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.RouteResponseDto;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteChargingStop;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Segment;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Type;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;

import static com.evfleet.systemzarzadzaniaflotaev.service.GeoDistance.haversineKm;

/** Symuluje przejazd kierowcy według osi czasu trasy. */
@Service
@Slf4j
public class RouteTrackingService {

    /** Etapy przejazdu widoczne w panelach. */
    public enum Phase {
        /** Jazda do celu. */
        DO_CELU,
        /** Czekanie na zajętą ładowarkę. */
        CZEKA_NA_LADOWARKE,
        /** Ładowanie na stacji. */
        LADOWANIE,
        /** Na miejscu docelowym. */
        NA_MIEJSCU,
        /** Powrót do bazy. */
        POWROT,
        /** Pojazd w bazie. */
        W_BAZIE
    }

    /**
     * Symulowana pozycja, bateria i ETA pojazdu.
     *
     * @param routeId ID trasy
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @param phase etap przejazdu
     * @param progressPercent postęp etapu w %
     * @param stationName nazwa stacji albo null
     * @param eta przewidywany koniec etapu
     * @param socPercent stan baterii w %
     * @param note opis zdarzenia
     */
    public record SimulatedPosition(Long routeId, double latitude, double longitude, Phase phase,
                                    int progressPercent, String stationName, LocalDateTime eta, Double socPercent,
                                    String note) {
    }

    /**
     * Etap podróży dla kierowcy.
     *
     * @param type rodzaj kroku
     * @param durationMinutes czas trwania w minutach albo null
     * @param distanceKm dystans w km
     * @param stationName nazwa stacji albo null
     * @param startSocPercent stan baterii na początku w %
     * @param endSocPercent stan baterii na końcu w %
     * @param note opis zdarzenia
     */
    public record TimelineStep(Type type, Double durationMinutes, double distanceKm, String stationName,
                               double startSocPercent, double endSocPercent, String note) {
    }

    /**
     * Pozycja, przebieg i etapy trasy dla kierowcy.
     *
     * @param position aktualna pozycja
     * @param path przebieg trasy [długość, szerokość]
     * @param timeline kroki osi czasu
     */
    public record RouteTracking(SimulatedPosition position, List<double[]> path, List<TimelineStep> timeline) {
    }

    /**
     * Przebieg trasy z czasem jazdy w każdym punkcie.
     *
     * @param points punkty przebiegu [długość, szerokość]
     * @param legSeconds czas każdego odcinka w sekundach
     * @param legKm długość każdego odcinka w km
     * @param legSpeedFactors mnożnik zużycia każdego odcinka
     */
    private record TimedPath(List<double[]> points, List<Double> legSeconds, List<Double> legKm, List<Double> legSpeedFactors) {
        /**
         * Zwraca łączny czas jazdy po przebiegu.
         *
         * @return czas całej trasy w sekundach
         */
        double totalSeconds() {
            return points.get(points.size() - 1)[2];
        }

        /**
         * Zwraca średni mnożnik prędkości całego przebiegu.
         *
         * @return średni mnożnik zużycia
         */
        double averageSpeedFactor() {
            double km = legKm.stream().mapToDouble(Double::doubleValue).sum();
            double weighted = 0;
            for (int i = 0; i < legKm.size(); i++) {
                weighted += legKm.get(i) * legSpeedFactors.get(i);
            }
            return km > 0 ? weighted / km : 1.0;
        }
    }

    /** Szansa i długość korka. */
    private static final double TRAFFIC_PROBABILITY = 0.35;
    /** Najmniejsze opóźnienie przez korek (część czasu jazdy). */
    private static final double TRAFFIC_MIN_DELAY = 0.10;
    /** Największe opóźnienie przez korek (część czasu jazdy). */
    private static final double TRAFFIC_MAX_DELAY = 0.40;
    /** Szansa i czas oczekiwania na zajętą ładowarkę. */
    private static final double BUSY_CHARGER_PROBABILITY = 0.30;
    /** Najkrótsze czekanie na zajętą ładowarkę w minutach. */
    private static final double BUSY_CHARGER_MIN_MINUTES = 5;
    /** Najdłuższe czekanie na zajętą ładowarkę w minutach. */
    private static final double BUSY_CHARGER_MAX_MINUTES = 20;

    /** Serwis tras OSRM. */
    private final RouteService routeService;
    /** Serwis symulacji baterii. */
    private final BatterySimulationService batterySimulationService;
    /** Zegar symulacji. */
    private final SimulationClockService clock;
    /** Czy losować zdarzenia na trasie. */
    private final boolean randomEvents;
    /** Parser JSON. */
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Tworzy usługę z ustawieniem losowych zdarzeń.
     *
     * @param routeService serwis tras OSRM
     * @param batterySimulationService serwis symulacji baterii
     * @param clock zegar symulacji
     * @param randomEvents czy losować zdarzenia na trasie
     */
    public RouteTrackingService(RouteService routeService, BatterySimulationService batterySimulationService,
                                SimulationClockService clock,
                                @Value("${application.simulation.random-events:true}") boolean randomEvents) {
        this.routeService = routeService;
        this.batterySimulationService = batterySimulationService;
        this.clock = clock;
        this.randomEvents = randomEvents;
    }

    /**
     * Wyznacza przebieg dojazdu i tworzy oś czasu przy starcie trasy.
     *
     * @param route trasa
     * @param vehicle pojazd
     * @param temperatureC temperatura w °C
     * @param driverLatitude szerokość geograficzna kierowcy albo null
     * @param driverLongitude długość geograficzna kierowcy albo null
     */
    public void recordOutboundPath(RouteEntity route, Vehicle vehicle, double temperatureC,
                                   Double driverLatitude, Double driverLongitude) {
        if (route.getStartLat() == null || route.getEndLat() == null) {
            return;
        }

        Optional<TimedPath> path = Optional.empty();
        if (driverLatitude != null && driverLongitude != null) {
            path = fetchTimedPath(route, outboundPoints(route, driverLongitude, driverLatitude));
        }
        if (path.isEmpty()) {
            path = fetchTimedPath(route, outboundPoints(route, route.getStartLng(), route.getStartLat()));
        }
        path.ifPresent(timedPath -> {
            storePath(route, timedPath);
            saveTimeline(route, buildOutboundTimeline(route, vehicle, temperatureC, timedPath));
        });
    }

    /**
     * Wyznacza powrót do bazy i dopisuje go do osi czasu.
     *
     * @param route trasa
     * @param vehicle pojazd
     * @param temperatureC temperatura w °C
     */
    public void recordReturnPath(RouteEntity route, Vehicle vehicle, double temperatureC) {
        if (route.getStartLat() == null || route.getEndLat() == null) {
            return;
        }
        Optional<TimedPath> path = fetchTimedPath(route,
                List.of(new double[]{route.getEndLng(), route.getEndLat()}, new double[]{route.getStartLng(), route.getStartLat()}));
        if (path.isEmpty()) {
            route.setPathGeometry(null);
            return;
        }
        storePath(route, path.get());

        Optional<RouteTimeline> timeline = readTimeline(route);
        if (timeline.isEmpty() || route.getStartedAt() == null || route.getArrivedAt() == null) {
            return;
        }
        double arrivedSec = clock.simulatedSeconds(route.getStartedAt(), route.getArrivedAt());
        double consumption = batterySimulationService.getConsumption(vehicle, temperatureC);

        List<Segment> segments = new ArrayList<>();
        double energyKWh = 0;
        for (Segment segment : timeline.get().segments()) {
            if (segment.type() == Type.RETURN) continue;
            if (segment.type() == Type.AT_DESTINATION) {
                energyKWh = segment.startEnergyKWh();
                segment = new Segment(Type.AT_DESTINATION, segment.startSec(), Math.max(segment.startSec(), arrivedSec),
                        segment.pathFromSec(), segment.pathToSec(), energyKWh, energyKWh, 0, null, null);
            }
            segments.add(segment);
        }

        TimedPath returnPath = path.get();
        double seconds = returnPath.totalSeconds();
        double km = returnPath.legKm().get(0);
        double delay = trafficDelay(eventRandom(route, 2), seconds);
        segments.add(new Segment(Type.RETURN, arrivedSec, arrivedSec + seconds + delay, 0, seconds,
                energyKWh, Math.max(0, energyKWh - km * consumption * returnPath.legSpeedFactors().get(0)), km, null,
                trafficNote(delay)));
        saveTimeline(route, new RouteTimeline(timeline.get().capacityKWh(), segments));
    }

    /**
     * Zwraca energię w celu i dystans dojazdu z osi czasu.
     *
     * @param route trasa
     * @return [zużyta energia w kWh, dystans w km] albo pusty wynik
     */
    public Optional<double[]> outboundResult(RouteEntity route) {
        return readTimeline(route).flatMap(timeline -> timeline.segments().stream()
                .filter(segment -> segment.type() == Type.AT_DESTINATION)
                .findFirst()
                .map(atDestination -> new double[]{atDestination.startEnergyKWh(), timeline.segments().stream()
                        .filter(segment -> segment.type() == Type.DRIVE).mapToDouble(Segment::distanceKm).sum()}));
    }

    /**
     * Zwraca energię po powrocie i dystans powrotu z osi czasu.
     *
     * @param route trasa
     * @return [zużyta energia w kWh, dystans w km] albo pusty wynik
     */
    public Optional<double[]> returnResult(RouteEntity route) {
        return readTimeline(route).flatMap(timeline -> timeline.segments().stream()
                .filter(segment -> segment.type() == Type.RETURN)
                .findFirst()
                .map(segment -> new double[]{segment.endEnergyKWh(), segment.distanceKm()}));
    }

    /**
     * Tworzy oś czasu dojazdu: jazda, kolejka, ładowanie, pobyt w celu.
     *
     * @param route trasa
     * @param vehicle pojazd
     * @param temperatureC temperatura w °C
     * @param path przebieg z czasami odcinków
     * @return oś czasu dojazdu
     */
    private RouteTimeline buildOutboundTimeline(RouteEntity route, Vehicle vehicle, double temperatureC, TimedPath path) {
        double capacityKWh = vehicle.getBatteryCapacityKWh();
        double consumption = batterySimulationService.getConsumption(vehicle, temperatureC);
        double vehicleMaxPowerKW = BatterySimulationService.getMaxChargingPowerKW(vehicle);
        double energyKWh = vehicle.getStateOfCharge() / 100.0 * capacityKWh;
        double reserveKWh = BatterySimulationService.RESERVE_PERCENT / 100.0 * capacityKWh;
        Random events = eventRandom(route, 1);

        List<Segment> segments = new ArrayList<>();
        List<RouteChargingStop> stops = route.getChargingStops();
        double time = 0;
        double pathClock = 0;

        for (int leg = 0; leg < path.legSeconds().size(); leg++) {
            double seconds = path.legSeconds().get(leg);
            double km = path.legKm().get(leg);
            double delay = trafficDelay(events, seconds);
            double endEnergy = Math.max(0, energyKWh - km * consumption * path.legSpeedFactors().get(leg));
            segments.add(new Segment(Type.DRIVE, time, time + seconds + delay, pathClock, pathClock + seconds,
                    energyKWh, endEnergy, km, null, trafficNote(delay)));
            time += seconds + delay;
            pathClock += seconds;
            energyKWh = endEnergy;

            if (leg < stops.size()) {
                RouteChargingStop stop = stops.get(leg);

                double waitSeconds = busyChargerWait(events);
                if (waitSeconds > 0) {
                    segments.add(new Segment(Type.WAIT, time, time + waitSeconds, pathClock, pathClock, energyKWh, energyKWh, 0,
                            stop.getName(), String.format(Locale.forLanguageTag("pl"), "Ładowarka zajęta, kolejka %.0f min", waitSeconds / 60)));
                    time += waitSeconds;
                }

                // Ładuje do poziomu z planu albo potrzebnego przy bieżącym zużyciu
                double plannedKWh = stop.getTargetSocPercent() != null
                        ? stop.getTargetSocPercent() / 100 * capacityKWh
                        : energyKWh + stop.getChargeKWh();
                double neededKWh = energyToNextPoint(path, leg, stops.size(), route, consumption) + reserveKWh;
                double targetKWh = Math.min(capacityKWh, Math.max(energyKWh, Math.max(plannedKWh, neededKWh)));
                double powerKW = stop.getChargingPowerKW() != null
                        ? stop.getChargingPowerKW()
                        : BatterySimulationService.getEffectiveChargingPowerKW(null, vehicleMaxPowerKW);
                double chargingSeconds = BatterySimulationService.chargingMinutes(energyKWh, targetKWh, capacityKWh, powerKW) * 60;

                segments.add(new Segment(Type.CHARGE, time, time + chargingSeconds, pathClock, pathClock,
                        energyKWh, targetKWh, 0, stop.getName(), null));
                time += chargingSeconds;
                energyKWh = targetKWh;
            }
        }

        segments.add(new Segment(Type.AT_DESTINATION, time, null, pathClock, pathClock, energyKWh, energyKWh, 0, null, null));
        return new RouteTimeline(capacityKWh, segments);
    }

    /**
     * Zwraca energię potrzebną do następnego postoju albo na dojazd i powrót.
     *
     * @param path przebieg z czasami odcinków
     * @param leg numer odcinka
     * @param stopCount liczba postojów
     * @param route trasa
     * @param consumption zużycie w kWh/km
     * @return energia w kWh
     */
    private static double energyToNextPoint(TimedPath path, int leg, int stopCount, RouteEntity route, double consumption) {
        if (leg + 1 < stopCount) {
            return path.legKm().get(leg + 1) * consumption * path.legSpeedFactors().get(leg + 1);
        }
        double toDestinationKWh = 0;
        for (int next = leg + 1; next < path.legKm().size(); next++) {
            toDestinationKWh += path.legKm().get(next) * consumption * path.legSpeedFactors().get(next);
        }
        // Szacuje powrót długością trasy z planu
        double returnKm = route.getDistanceKm() != null
                ? route.getDistanceKm()
                : path.legKm().stream().mapToDouble(Double::doubleValue).sum();
        return toDestinationKWh + returnKm * consumption * path.averageSpeedFactor();
    }

    /**
     * Tworzy generator zdarzeń zależny od numeru trasy.
     *
     * @param route trasa
     * @param salt liczba odróżniająca losowania
     * @return generator liczb losowych dla trasy
     */
    private static Random eventRandom(RouteEntity route, long salt) {
        long id = route.getId() != null ? route.getId() : 0;
        return new Random(id * 1_000_003L + salt);
    }

    /**
     * Losuje opóźnienie przez korek.
     *
     * @param events generator zdarzeń
     * @param driveSeconds czas jazdy w sekundach
     * @return opóźnienie w sekundach
     */
    private double trafficDelay(Random events, double driveSeconds) {
        double roll = events.nextDouble();
        double length = events.nextDouble();
        if (!randomEvents || roll >= TRAFFIC_PROBABILITY) {
            return 0;
        }
        return driveSeconds * (TRAFFIC_MIN_DELAY + length * (TRAFFIC_MAX_DELAY - TRAFFIC_MIN_DELAY));
    }

    /**
     * Losuje czas oczekiwania na zajętą ładowarkę.
     *
     * @param events generator zdarzeń
     * @return czas czekania w sekundach
     */
    private double busyChargerWait(Random events) {
        double roll = events.nextDouble();
        double length = events.nextDouble();
        if (!randomEvents || roll >= BUSY_CHARGER_PROBABILITY) {
            return 0;
        }
        return (BUSY_CHARGER_MIN_MINUTES + length * (BUSY_CHARGER_MAX_MINUTES - BUSY_CHARGER_MIN_MINUTES)) * 60;
    }

    /**
     * Zwraca opis korka.
     *
     * @param delaySeconds opóźnienie w sekundach
     * @return opis korka
     */
    private static String trafficNote(double delaySeconds) {
        return delaySeconds > 0 ? String.format(Locale.forLanguageTag("pl"), "Korek: +%.0f min", delaySeconds / 60) : null;
    }

    /**
     * Zwraca punkty dojazdu: start, postoje i cel.
     *
     * @param route trasa
     * @param originLon długość geograficzna punktu startu
     * @param originLat szerokość geograficzna punktu startu
     * @return punkty trasy [długość, szerokość]
     */
    private List<double[]> outboundPoints(RouteEntity route, double originLon, double originLat) {
        List<double[]> points = new ArrayList<>();
        points.add(new double[]{originLon, originLat});
        route.getChargingStops().forEach(stop -> points.add(new double[]{stop.getLongitude(), stop.getLatitude()}));
        points.add(new double[]{route.getEndLng(), route.getEndLat()});
        return points;
    }

    /**
     * Pobiera przebieg trasy z OSRM, przy błędzie zwraca pusty wynik.
     *
     * @param route trasa
     * @param points punkty trasy [długość, szerokość]
     * @return przebieg z czasami albo pusty wynik
     */
    private Optional<TimedPath> fetchTimedPath(RouteEntity route, List<double[]> points) {
        try {
            return Optional.of(toTimedPath(routeService.getTimedRouteThroughPoints(points)));
        } catch (RuntimeException e) {
            log.warn("Nie udało się wyznaczyć przebiegu trasy {}: {}", route.getId(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Zamienia trasę z OSRM na przebieg z czasami i danymi odcinków.
     *
     * @param osrmRoute trasa z OSRM
     * @return przebieg z czasami odcinków
     */
    private TimedPath toTimedPath(RouteResponseDto.Route osrmRoute) {
        List<List<Double>> coordinates = osrmRoute.getGeometry().getCoordinates();
        List<RouteResponseDto.Leg> legs = osrmRoute.getLegs() != null ? osrmRoute.getLegs() : List.of();

        List<Double> stepSeconds = new ArrayList<>();
        boolean annotated = !legs.isEmpty();
        for (RouteResponseDto.Leg leg : legs) {
            List<Double> durations = leg.getAnnotation() != null ? leg.getAnnotation().getDuration() : null;
            if (durations == null || durations.isEmpty()) {
                annotated = false;
                break;
            }
            double sum = durations.stream().mapToDouble(Double::doubleValue).sum();
            double scale = sum > 0 ? leg.getDuration() / sum : 1;
            durations.forEach(seconds -> stepSeconds.add(seconds * scale));
        }

        // Bez czasów fragmentów przyjmuje stałą prędkość
        if (!annotated || stepSeconds.size() != coordinates.size() - 1) {
            stepSeconds.clear();
            double totalKm = 0;
            for (int i = 1; i < coordinates.size(); i++) {
                totalKm += stepKm(coordinates, i);
            }
            for (int i = 1; i < coordinates.size(); i++) {
                stepSeconds.add(totalKm > 0 ? stepKm(coordinates, i) / totalKm * osrmRoute.getDuration() : 0);
            }
        }

        List<double[]> points = new ArrayList<>();
        double pathClock = 0;
        for (int i = 0; i < coordinates.size(); i++) {
            if (i > 0) pathClock += stepSeconds.get(i - 1);
            points.add(new double[]{coordinates.get(i).get(0), coordinates.get(i).get(1), pathClock});
        }

        List<Double> legSeconds = new ArrayList<>();
        List<Double> legKm = new ArrayList<>();
        List<Double> legFactors = new ArrayList<>();
        if (legs.isEmpty()) {
            legSeconds.add(pathClock);
            legKm.add(osrmRoute.getDistance() / 1000.0);
            legFactors.add(BatterySimulationService.getRouteSpeedFactor(osrmRoute));
        } else {
            // Skaluje czasy odcinków do czasu przebiegu
            double legTotal = legs.stream().mapToDouble(RouteResponseDto.Leg::getDuration).sum();
            for (RouteResponseDto.Leg leg : legs) {
                legSeconds.add(legTotal > 0 ? leg.getDuration() / legTotal * pathClock : 0);
                legKm.add(leg.getDistance() / 1000.0);
                legFactors.add(legSpeedFactor(leg));
            }
        }
        return new TimedPath(points, legSeconds, legKm, legFactors);
    }

    /**
     * Zwraca mnożnik prędkości odcinka.
     *
     * @param leg odcinek trasy z OSRM
     * @return mnożnik zużycia
     */
    private static double legSpeedFactor(RouteResponseDto.Leg leg) {
        RouteResponseDto.Route single = new RouteResponseDto.Route();
        single.setDistance(leg.getDistance());
        single.setDuration(leg.getDuration());
        single.setLegs(List.of(leg));
        return BatterySimulationService.getRouteSpeedFactor(single);
    }

    /**
     * Zwraca długość fragmentu przebiegu w km.
     *
     * @param coordinates punkty [długość, szerokość]
     * @param i numer punktu
     * @return odległość do następnego punktu w km
     */
    private static double stepKm(List<List<Double>> coordinates, int i) {
        return haversineKm(coordinates.get(i - 1).get(0), coordinates.get(i - 1).get(1),
                coordinates.get(i).get(0), coordinates.get(i).get(1));
    }

    /**
     * Zapisuje przebieg trasy w trasie.
     *
     * @param route trasa
     * @param path przebieg z czasami odcinków
     */
    private void storePath(RouteEntity route, TimedPath path) {
        route.setPathGeometry(path.points().stream()
                .map(point -> String.format(Locale.US, "%.6f,%.6f,%.1f", point[0], point[1], point[2]))
                .collect(Collectors.joining(";")));
        route.setPlannedDurationSeconds(path.totalSeconds());
    }

    /**
     * Zapisuje oś czasu jako JSON.
     *
     * @param route trasa
     * @param timeline oś czasu
     */
    private void saveTimeline(RouteEntity route, RouteTimeline timeline) {
        try {
            route.setTimeline(objectMapper.writeValueAsString(timeline));
        } catch (JsonProcessingException e) {
            log.warn("Nie udało się zapisać osi czasu trasy {}: {}", route.getId(), e.getMessage());
        }
    }

    /**
     * Odczytuje oś czasu z JSON.
     *
     * @param route trasa
     * @return oś czasu albo pusty wynik
     */
    private Optional<RouteTimeline> readTimeline(RouteEntity route) {
        if (route.getTimeline() == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(route.getTimeline(), RouteTimeline.class));
        } catch (JsonProcessingException e) {
            log.warn("Nie udało się odczytać osi czasu trasy {}: {}", route.getId(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Zwraca pozycję, przebieg i etapy trasy dla kierowcy.
     *
     * @param route trasa
     * @param now chwila odczytu
     * @return trasa, pozycja i oś czasu albo pusty wynik
     */
    public Optional<RouteTracking> getTracking(RouteEntity route, LocalDateTime now) {
        List<TimelineStep> steps = readTimeline(route).map(this::toSteps).orElse(List.of());
        return getPosition(route, now).map(position -> new RouteTracking(position,
                parseLine(route.getPathGeometry()).stream().map(point -> new double[]{point[1], point[0]}).toList(), steps));
    }

    /**
     * Zamienia oś czasu na listę etapów.
     *
     * @param timeline oś czasu
     * @return kroki dla panelu kierowcy
     */
    private List<TimelineStep> toSteps(RouteTimeline timeline) {
        return timeline.segments().stream()
                .map(segment -> new TimelineStep(segment.type(),
                        segment.endSec() != null ? (segment.endSec() - segment.startSec()) / 60 : null,
                        segment.distanceKm(), segment.stationName(),
                        segment.startEnergyKWh() / timeline.capacityKWh() * 100,
                        segment.endEnergyKWh() / timeline.capacityKWh() * 100,
                        segment.note()))
                .toList();
    }

    /**
     * Zwraca symulowaną pozycję pojazdu w danej chwili.
     *
     * @param route trasa
     * @param now chwila odczytu
     * @return pozycja albo pusty wynik
     */
    public Optional<SimulatedPosition> getPosition(RouteEntity route, LocalDateTime now) {
        if (route.getStartedAt() == null || route.getPathGeometry() == null
                || route.getPlannedDurationSeconds() == null || route.getPlannedDurationSeconds() <= 0) {
            return Optional.empty();
        }

        List<double[]> line = parseLine(route.getPathGeometry());
        Optional<RouteTimeline> timeline = readTimeline(route);
        if (timeline.isPresent() && line.get(0).length > 2) {
            return Optional.of(timelinePosition(route, timeline.get(), line, now));
        }

        // Trasy bez osi czasu liczy ze stałą prędkością
        double[] kmAlongLine = cumulativeKm(line);
        return Optional.of(route.getArrivedAt() != null
                ? legacyReturnPosition(route, line, kmAlongLine, now)
                : legacyOutboundPosition(route, line, kmAlongLine, now));
    }

    /**
     * Odczytuje pozycję, fazę, baterię i ETA z osi czasu.
     *
     * @param route trasa
     * @param timeline oś czasu
     * @param line punkty przebiegu [długość, szerokość, sekunda]
     * @param now chwila odczytu
     * @return pozycja
     */
    private SimulatedPosition timelinePosition(RouteEntity route, RouteTimeline timeline, List<double[]> line, LocalDateTime now) {
        double time = clock.simulatedSeconds(route.getStartedAt(), now);
        double pathTotal = line.get(line.size() - 1)[2];
        double capacity = timeline.capacityKWh();

        if (route.getArrivedAt() != null) {
            Segment ret = timeline.segments().stream().filter(segment -> segment.type() == Type.RETURN).findFirst().orElse(null);
            if (ret == null) {
                double[] end = pointAtTime(line, pathTotal);
                return new SimulatedPosition(route.getId(), end[1], end[0], Phase.W_BAZIE, 100, null, null, null, null);
            }
            if (time >= ret.endSec()) {
                double[] end = pointAtTime(line, ret.pathToSec());
                return new SimulatedPosition(route.getId(), end[1], end[0], Phase.W_BAZIE, 100, null, null,
                        ret.endEnergyKWh() / capacity * 100, null);
            }
            double fraction = fraction(ret, time);
            double[] point = pointAtTime(line, ret.pathFromSec() + fraction * (ret.pathToSec() - ret.pathFromSec()));
            return new SimulatedPosition(route.getId(), point[1], point[0], Phase.POWROT, (int) Math.round(fraction * 100), null,
                    clock.realTimeAfter(route.getStartedAt(), ret.endSec()), energyAt(ret, fraction) / capacity * 100, ret.note());
        }

        // ETA to koniec ostatniego odcinka jazdy
        double arrivalSec = timeline.segments().stream()
                .filter(segment -> segment.type() == Type.DRIVE)
                .mapToDouble(Segment::endSec).max().orElse(0);
        LocalDateTime eta = clock.realTimeAfter(route.getStartedAt(), arrivalSec);

        for (Segment segment : timeline.segments()) {
            if (segment.type() == Type.RETURN) continue;
            if (segment.endSec() != null && time >= segment.endSec()) continue;

            double fraction = fraction(segment, time);
            double pathTime = segment.pathFromSec() + fraction * (segment.pathToSec() - segment.pathFromSec());
            double[] point = pointAtTime(line, pathTime);
            int progress = pathTotal > 0 ? (int) Math.round(pathTime / pathTotal * 100) : 100;
            double soc = energyAt(segment, fraction) / capacity * 100;

            return switch (segment.type()) {
                case DRIVE -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.DO_CELU, progress, null, eta, soc, segment.note());
                case WAIT -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.CZEKA_NA_LADOWARKE, progress,
                        segment.stationName(), eta, soc, segment.note());
                case CHARGE -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.LADOWANIE, progress,
                        segment.stationName(), eta, soc, null);
                default -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.NA_MIEJSCU, 100, null, null, soc, null);
            };
        }

        double[] end = pointAtTime(line, pathTotal);
        return new SimulatedPosition(route.getId(), end[1], end[0], Phase.NA_MIEJSCU, 100, null, null, null, null);
    }

    /**
     * Zwraca, jaka część odcinka już minęła.
     *
     * @param segment odcinek osi czasu
     * @param time czas symulacji w sekundach
     * @return ukończona część odcinka (0–1)
     */
    private static double fraction(Segment segment, double time) {
        if (segment.endSec() == null || segment.endSec() <= segment.startSec()) {
            return 0;
        }
        return Math.clamp((time - segment.startSec()) / (segment.endSec() - segment.startSec()), 0.0, 1.0);
    }

    /**
     * Zwraca energię w danym miejscu odcinka.
     *
     * @param segment odcinek osi czasu
     * @param fraction ukończona część odcinka (0–1)
     * @return energia w kWh
     */
    private static double energyAt(Segment segment, double fraction) {
        return segment.startEnergyKWh() + (segment.endEnergyKWh() - segment.startEnergyKWh()) * fraction;
    }

    /**
     * Zwraca punkt przebiegu po danym czasie jazdy.
     *
     * @param line punkty przebiegu [długość, szerokość, sekunda]
     * @param pathTime sekunda jazdy
     * @return punkt [długość, szerokość]
     */
    private static double[] pointAtTime(List<double[]> line, double pathTime) {
        for (int i = 1; i < line.size(); i++) {
            double[] to = line.get(i);
            if (to[2] >= pathTime) {
                double[] from = line.get(i - 1);
                double span = to[2] - from[2];
                double ratio = span > 0 ? (pathTime - from[2]) / span : 0;
                return new double[]{from[0] + (to[0] - from[0]) * ratio, from[1] + (to[1] - from[1]) * ratio};
            }
        }
        return line.get(line.size() - 1);
    }

    /**
     * Zwraca pozycję w dojeździe dla tras bez osi czasu.
     *
     * @param route trasa
     * @param line punkty przebiegu [długość, szerokość, sekunda]
     * @param kmAlongLine kilometr trasy dla każdego punktu
     * @param now chwila odczytu
     * @return pozycja w drodze do celu
     */
    private SimulatedPosition legacyOutboundPosition(RouteEntity route, List<double[]> line, double[] kmAlongLine, LocalDateTime now) {
        double duration = route.getPlannedDurationSeconds();
        double totalKm = kmAlongLine[kmAlongLine.length - 1];
        double time = clock.simulatedSeconds(route.getStartedAt(), now);
        double chargingSoFar = 0;
        double totalCharging = route.getChargingStops().stream().mapToDouble(stop -> stop.getChargingMinutes() * 60).sum();
        LocalDateTime eta = clock.realTimeAfter(route.getStartedAt(), duration + totalCharging);

        for (RouteChargingStop stop : route.getChargingStops()) {
            double stopKm = kmAlongLine[nearestIndex(line, stop.getLongitude(), stop.getLatitude())];
            double arrivalClock = stopKm / totalKm * duration + chargingSoFar;
            double chargingSeconds = stop.getChargingMinutes() * 60;

            if (time < arrivalClock) {
                break;
            }
            if (time < arrivalClock + chargingSeconds) {
                return legacyPosition(route, line, kmAlongLine, stopKm / totalKm, Phase.LADOWANIE, stop.getName(), eta);
            }
            chargingSoFar += chargingSeconds;
        }

        double fraction = (time - chargingSoFar) / duration;
        return fraction >= 1
                ? legacyPosition(route, line, kmAlongLine, 1, Phase.NA_MIEJSCU, null, null)
                : legacyPosition(route, line, kmAlongLine, fraction, Phase.DO_CELU, null, eta);
    }

    /**
     * Zwraca pozycję w powrocie dla tras bez osi czasu.
     *
     * @param route trasa
     * @param line punkty przebiegu [długość, szerokość, sekunda]
     * @param kmAlongLine kilometr trasy dla każdego punktu
     * @param now chwila odczytu
     * @return pozycja w drodze do bazy
     */
    private SimulatedPosition legacyReturnPosition(RouteEntity route, List<double[]> line, double[] kmAlongLine, LocalDateTime now) {
        double fraction = clock.simulatedSeconds(route.getArrivedAt(), now) / route.getPlannedDurationSeconds();
        return fraction >= 1
                ? legacyPosition(route, line, kmAlongLine, 1, Phase.W_BAZIE, null, null)
                : legacyPosition(route, line, kmAlongLine, fraction, Phase.POWROT, null,
                        clock.realTimeAfter(route.getArrivedAt(), route.getPlannedDurationSeconds()));
    }

    /**
     * Tworzy pozycję w danym miejscu przebiegu.
     *
     * @param route trasa
     * @param line punkty przebiegu [długość, szerokość]
     * @param kmAlongLine kilometr trasy dla każdego punktu
     * @param fraction ukończona część trasy (0–1)
     * @param phase etap przejazdu
     * @param stationName nazwa stacji albo null
     * @param eta przewidywany koniec etapu
     * @return pozycja
     */
    private SimulatedPosition legacyPosition(RouteEntity route, List<double[]> line, double[] kmAlongLine, double fraction,
                                             Phase phase, String stationName, LocalDateTime eta) {
        double[] point = pointAtFraction(line, kmAlongLine, fraction);
        return new SimulatedPosition(route.getId(), point[1], point[0], phase, (int) Math.round(fraction * 100), stationName,
                eta, null, null);
    }

    /**
     * Zwraca punkt przebiegu w danej części dystansu.
     *
     * @param line punkty przebiegu [długość, szerokość]
     * @param kmAlongLine kilometr trasy dla każdego punktu
     * @param fraction ukończona część trasy (0–1)
     * @return punkt [długość, szerokość]
     */
    private double[] pointAtFraction(List<double[]> line, double[] kmAlongLine, double fraction) {
        double targetKm = fraction * kmAlongLine[kmAlongLine.length - 1];
        for (int i = 1; i < line.size(); i++) {
            if (kmAlongLine[i] >= targetKm) {
                double segmentKm = kmAlongLine[i] - kmAlongLine[i - 1];
                double ratio = segmentKm > 0 ? (targetKm - kmAlongLine[i - 1]) / segmentKm : 0;
                double[] from = line.get(i - 1);
                double[] to = line.get(i);
                return new double[]{from[0] + (to[0] - from[0]) * ratio, from[1] + (to[1] - from[1]) * ratio};
            }
        }
        return line.get(line.size() - 1);
    }

    /**
     * Zwraca indeks punktu przebiegu najbliższego współrzędnym.
     *
     * @param line punkty przebiegu [długość, szerokość]
     * @param lon długość geograficzna
     * @param lat szerokość geograficzna
     * @return numer najbliższego punktu
     */
    private int nearestIndex(List<double[]> line, double lon, double lat) {
        int nearest = 0;
        double nearestKm = Double.MAX_VALUE;
        for (int i = 0; i < line.size(); i++) {
            double km = haversineKm(lon, lat, line.get(i)[0], line.get(i)[1]);
            if (km < nearestKm) {
                nearestKm = km;
                nearest = i;
            }
        }
        return nearest;
    }

    /**
     * Zwraca odległość od startu dla każdego punktu przebiegu.
     *
     * @param line punkty przebiegu [długość, szerokość]
     * @return kilometr trasy dla każdego punktu
     */
    private double[] cumulativeKm(List<double[]> line) {
        double[] km = new double[line.size()];
        for (int i = 1; i < line.size(); i++) {
            km[i] = km[i - 1] + haversineKm(line.get(i - 1)[0], line.get(i - 1)[1], line.get(i)[0], line.get(i)[1]);
        }
        return km;
    }

    /**
     * Odczytuje punkty przebiegu z tekstu.
     *
     * @param geometry zapisany przebieg trasy
     * @return punkty przebiegu
     */
    private List<double[]> parseLine(String geometry) {
        return Arrays.stream(geometry.split(";"))
                .map(point -> Arrays.stream(point.split(",")).mapToDouble(Double::parseDouble).toArray())
                .toList();
    }
}
