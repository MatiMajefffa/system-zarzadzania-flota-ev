package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.RouteResponseDto;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteChargingStop;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Segment;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Type;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.evfleet.systemzarzadzaniaflotaev.service.GeoDistance.haversineKm;

/**
 * Symuluje przejazd kierowcy. Przy starcie trasy budowana jest oś czasu (jazda, ładowanie na postojach,
 * pobyt w celu), a po zgłoszeniu dojazdu dochodzi powrót do bazy. Czasy jazdy pochodzą z OSRM dla każdego
 * fragmentu drogi, czas ładowania z krzywej ładowania. Pozycja i poziom baterii to odczyt osi w danej chwili.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RouteTrackingService {

    public enum Phase { DO_CELU, LADOWANIE, NA_MIEJSCU, POWROT, W_BAZIE }

    // eta: szacowana godzina dojazdu do celu (w drodze, z postojami ładowania) albo do bazy (w powrocie);
    // pusta, gdy pojazd już jest na miejscu. socPercent: symulowany poziom baterii (pusty dla starszych tras)
    public record SimulatedPosition(Long routeId, double latitude, double longitude, Phase phase,
                                    int progressPercent, String stationName, LocalDateTime eta, Double socPercent) {
    }

    // Etap podróży do pokazania kierowcy
    public record TimelineStep(Type type, Double durationMinutes, double distanceKm, String stationName,
                               double startSocPercent, double endSocPercent) {
    }

    public record RouteTracking(SimulatedPosition position, List<double[]> path, List<TimelineStep> timeline) {
    }

    // Przebieg trasy z czasem jazdy od początku przebiegu w każdym punkcie: [długość, szerokość, sekundy]
    private record TimedPath(List<double[]> points, List<Double> legSeconds, List<Double> legKm) {
        double totalSeconds() {
            return points.get(points.size() - 1)[2];
        }
    }

    private final RouteService routeService;
    private final BatterySimulationService batterySimulationService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Ile razy symulowany przejazd biegnie szybciej niż w rzeczywistości
    @Value("${application.simulation.driving-speed}")
    private double drivingSpeed;

    // Trasa zaczyna się w miejscu kierowcy; gdy jest nieznane lub poza mapą, startuje z bazy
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

    // Po dojeździe symulacja prowadzi z celu do bazy; wywoływane po ustawieniu arrivedAt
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
        double arrivedSec = simulatedSeconds(route.getStartedAt(), route.getArrivedAt());
        double consumption = batterySimulationService.getConsumption(vehicle, temperatureC);

        List<Segment> segments = new ArrayList<>();
        double energyKWh = 0;
        for (Segment segment : timeline.get().segments()) {
            if (segment.type() == Type.RETURN) continue;
            if (segment.type() == Type.AT_DESTINATION) {
                energyKWh = segment.startEnergyKWh();
                segment = new Segment(Type.AT_DESTINATION, segment.startSec(), Math.max(segment.startSec(), arrivedSec),
                        segment.pathFromSec(), segment.pathToSec(), energyKWh, energyKWh, 0, null);
            }
            segments.add(segment);
        }

        double seconds = path.get().totalSeconds();
        double km = path.get().legKm().get(0);
        segments.add(new Segment(Type.RETURN, arrivedSec, arrivedSec + seconds, 0, seconds,
                energyKWh, Math.max(0, energyKWh - km * consumption), km, null));
        saveTimeline(route, new RouteTimeline(timeline.get().capacityKWh(), segments));
    }

    // Energia w celu i dystans dojazdu według osi czasu; puste dla tras bez osi
    public Optional<double[]> outboundResult(RouteEntity route) {
        return readTimeline(route).flatMap(timeline -> timeline.segments().stream()
                .filter(segment -> segment.type() == Type.AT_DESTINATION)
                .findFirst()
                .map(atDestination -> new double[]{atDestination.startEnergyKWh(), timeline.segments().stream()
                        .filter(segment -> segment.type() == Type.DRIVE).mapToDouble(Segment::distanceKm).sum()}));
    }

    // Energia po powrocie do bazy i dystans powrotu według osi czasu
    public Optional<double[]> returnResult(RouteEntity route) {
        return readTimeline(route).flatMap(timeline -> timeline.segments().stream()
                .filter(segment -> segment.type() == Type.RETURN)
                .findFirst()
                .map(segment -> new double[]{segment.endEnergyKWh(), segment.distanceKm()}));
    }

    private RouteTimeline buildOutboundTimeline(RouteEntity route, Vehicle vehicle, double temperatureC, TimedPath path) {
        double capacityKWh = vehicle.getBatteryCapacityKWh();
        double consumption = batterySimulationService.getConsumption(vehicle, temperatureC);
        double vehicleMaxPowerKW = BatterySimulationService.getMaxChargingPowerKW(vehicle);
        double energyKWh = vehicle.getStateOfCharge() / 100.0 * capacityKWh;
        double reserveKWh = BatterySimulationService.RESERVE_PERCENT / 100.0 * capacityKWh;

        List<Segment> segments = new ArrayList<>();
        List<RouteChargingStop> stops = route.getChargingStops();
        double clock = 0;
        double pathClock = 0;

        for (int leg = 0; leg < path.legSeconds().size(); leg++) {
            double seconds = path.legSeconds().get(leg);
            double km = path.legKm().get(leg);
            double endEnergy = Math.max(0, energyKWh - km * consumption);
            segments.add(new Segment(Type.DRIVE, clock, clock + seconds, pathClock, pathClock + seconds,
                    energyKWh, endEnergy, km, null));
            clock += seconds;
            pathClock += seconds;
            energyKWh = endEnergy;

            if (leg < stops.size()) {
                RouteChargingStop stop = stops.get(leg);
                // Ładowanie do poziomu z planu trasy, czyli tylko tyle, ile trzeba na dalszą drogę.
                // Gdy przy starcie zużycie jest większe niż przy planowaniu (np. zrobiło się zimniej),
                // pojazd doładowuje tyle, żeby dojechać dalej z rezerwą.
                double plannedKWh = stop.getTargetSocPercent() != null
                        ? stop.getTargetSocPercent() / 100 * capacityKWh
                        : energyKWh + stop.getChargeKWh();
                double neededKWh = kmToNextPoint(path, leg, stops.size(), route) * consumption + reserveKWh;
                double targetKWh = Math.min(capacityKWh, Math.max(energyKWh, Math.max(plannedKWh, neededKWh)));
                double powerKW = stop.getChargingPowerKW() != null
                        ? stop.getChargingPowerKW()
                        : BatterySimulationService.getEffectiveChargingPowerKW(null, vehicleMaxPowerKW);
                double chargingSeconds = BatterySimulationService.chargingMinutes(energyKWh, targetKWh, capacityKWh, powerKW) * 60;

                segments.add(new Segment(Type.CHARGE, clock, clock + chargingSeconds, pathClock, pathClock,
                        energyKWh, targetKWh, 0, stop.getName()));
                clock += chargingSeconds;
                energyKWh = targetKWh;
            }
        }

        segments.add(new Segment(Type.AT_DESTINATION, clock, null, pathClock, pathClock, energyKWh, energyKWh, 0, null));
        return new RouteTimeline(capacityKWh, segments);
    }

    // Dystans z postoju po odcinku "leg" do następnego punktu, w którym da się doładować:
    // następnego postoju albo, z ostatniego postoju, do celu i z powrotem do bazy
    private static double kmToNextPoint(TimedPath path, int leg, int stopCount, RouteEntity route) {
        if (leg + 1 < stopCount) {
            return path.legKm().get(leg + 1);
        }
        double toDestinationKm = path.legKm().stream().skip(leg + 1).mapToDouble(Double::doubleValue).sum();
        // Powrót nie jest jeszcze wyznaczony, więc przyjmujemy długość trasy z planu
        double returnKm = route.getDistanceKm() != null
                ? route.getDistanceKm()
                : path.legKm().stream().mapToDouble(Double::doubleValue).sum();
        return toDestinationKm + returnKm;
    }

    private List<double[]> outboundPoints(RouteEntity route, double originLon, double originLat) {
        List<double[]> points = new ArrayList<>();
        points.add(new double[]{originLon, originLat});
        route.getChargingStops().forEach(stop -> points.add(new double[]{stop.getLongitude(), stop.getLatitude()}));
        points.add(new double[]{route.getEndLng(), route.getEndLat()});
        return points;
    }

    // Brak mapy nie może blokować kierowcy, więc błąd oznacza tylko brak podglądu pozycji
    private Optional<TimedPath> fetchTimedPath(RouteEntity route, List<double[]> points) {
        try {
            return Optional.of(toTimedPath(routeService.getTimedRouteThroughPoints(points)));
        } catch (RuntimeException e) {
            log.warn("Nie udało się wyznaczyć przebiegu trasy {}: {}", route.getId(), e.getMessage());
            return Optional.empty();
        }
    }

    // Czas każdego fragmentu drogi z OSRM, przeskalowany tak, żeby suma zgadzała się z czasem odcinka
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

        // Bez szczegółowych czasów (albo gdy nie pasują do geometrii) przyjmujemy stałą prędkość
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
        double clock = 0;
        for (int i = 0; i < coordinates.size(); i++) {
            if (i > 0) clock += stepSeconds.get(i - 1);
            points.add(new double[]{coordinates.get(i).get(0), coordinates.get(i).get(1), clock});
        }

        List<Double> legSeconds = new ArrayList<>();
        List<Double> legKm = new ArrayList<>();
        if (legs.isEmpty()) {
            legSeconds.add(clock);
            legKm.add(osrmRoute.getDistance() / 1000.0);
        } else {
            // Przy stałej prędkości czasy odcinków też muszą sumować się do zegara przebiegu
            double legTotal = legs.stream().mapToDouble(RouteResponseDto.Leg::getDuration).sum();
            for (RouteResponseDto.Leg leg : legs) {
                legSeconds.add(legTotal > 0 ? leg.getDuration() / legTotal * clock : 0);
                legKm.add(leg.getDistance() / 1000.0);
            }
        }
        return new TimedPath(points, legSeconds, legKm);
    }

    private static double stepKm(List<List<Double>> coordinates, int i) {
        return haversineKm(coordinates.get(i - 1).get(0), coordinates.get(i - 1).get(1),
                coordinates.get(i).get(0), coordinates.get(i).get(1));
    }

    private void storePath(RouteEntity route, TimedPath path) {
        route.setPathGeometry(path.points().stream()
                .map(point -> String.format(Locale.US, "%.6f,%.6f,%.1f", point[0], point[1], point[2]))
                .collect(Collectors.joining(";")));
        route.setPlannedDurationSeconds(path.totalSeconds());
    }

    private void saveTimeline(RouteEntity route, RouteTimeline timeline) {
        try {
            route.setTimeline(objectMapper.writeValueAsString(timeline));
        } catch (JsonProcessingException e) {
            log.warn("Nie udało się zapisać osi czasu trasy {}: {}", route.getId(), e.getMessage());
        }
    }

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

    // Przebieg trasy jako punkty [szerokość, długość], aktualna pozycja i etapy podróży dla panelu kierowcy
    public Optional<RouteTracking> getTracking(RouteEntity route, LocalDateTime now) {
        List<TimelineStep> steps = readTimeline(route).map(this::toSteps).orElse(List.of());
        return getPosition(route, now).map(position -> new RouteTracking(position,
                parseLine(route.getPathGeometry()).stream().map(point -> new double[]{point[1], point[0]}).toList(), steps));
    }

    private List<TimelineStep> toSteps(RouteTimeline timeline) {
        return timeline.segments().stream()
                .map(segment -> new TimelineStep(segment.type(),
                        segment.endSec() != null ? (segment.endSec() - segment.startSec()) / 60 : null,
                        segment.distanceKm(), segment.stationName(),
                        segment.startEnergyKWh() / timeline.capacityKWh() * 100,
                        segment.endEnergyKWh() / timeline.capacityKWh() * 100))
                .toList();
    }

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

        // Trasy rozpoczęte przed wprowadzeniem osi czasu: stała prędkość na całym przebiegu
        double[] kmAlongLine = cumulativeKm(line);
        return Optional.of(route.getArrivedAt() != null
                ? legacyReturnPosition(route, line, kmAlongLine, now)
                : legacyOutboundPosition(route, line, kmAlongLine, now));
    }

    private SimulatedPosition timelinePosition(RouteEntity route, RouteTimeline timeline, List<double[]> line, LocalDateTime now) {
        double clock = simulatedSeconds(route.getStartedAt(), now);
        double pathTotal = line.get(line.size() - 1)[2];
        double capacity = timeline.capacityKWh();

        if (route.getArrivedAt() != null) {
            Segment ret = timeline.segments().stream().filter(segment -> segment.type() == Type.RETURN).findFirst().orElse(null);
            if (ret == null) {
                double[] end = pointAtTime(line, pathTotal);
                return new SimulatedPosition(route.getId(), end[1], end[0], Phase.W_BAZIE, 100, null, null, null);
            }
            if (clock >= ret.endSec()) {
                double[] end = pointAtTime(line, ret.pathToSec());
                return new SimulatedPosition(route.getId(), end[1], end[0], Phase.W_BAZIE, 100, null, null,
                        ret.endEnergyKWh() / capacity * 100);
            }
            double fraction = fraction(ret, clock);
            double[] point = pointAtTime(line, ret.pathFromSec() + fraction * (ret.pathToSec() - ret.pathFromSec()));
            return new SimulatedPosition(route.getId(), point[1], point[0], Phase.POWROT, (int) Math.round(fraction * 100), null,
                    realTimeAfter(route.getStartedAt(), ret.endSec()), energyAt(ret, fraction) / capacity * 100);
        }

        // Dojazd do celu: ostatnia chwila jazdy wyznacza ETA
        double arrivalSec = timeline.segments().stream()
                .filter(segment -> segment.type() == Type.DRIVE)
                .mapToDouble(Segment::endSec).max().orElse(0);
        LocalDateTime eta = realTimeAfter(route.getStartedAt(), arrivalSec);

        for (Segment segment : timeline.segments()) {
            if (segment.type() == Type.RETURN) continue;
            if (segment.endSec() != null && clock >= segment.endSec()) continue;

            double fraction = fraction(segment, clock);
            double pathTime = segment.pathFromSec() + fraction * (segment.pathToSec() - segment.pathFromSec());
            double[] point = pointAtTime(line, pathTime);
            int progress = pathTotal > 0 ? (int) Math.round(pathTime / pathTotal * 100) : 100;
            double soc = energyAt(segment, fraction) / capacity * 100;

            return switch (segment.type()) {
                case DRIVE -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.DO_CELU, progress, null, eta, soc);
                case CHARGE -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.LADOWANIE, progress,
                        segment.stationName(), eta, soc);
                default -> new SimulatedPosition(route.getId(), point[1], point[0], Phase.NA_MIEJSCU, 100, null, null, soc);
            };
        }

        double[] end = pointAtTime(line, pathTotal);
        return new SimulatedPosition(route.getId(), end[1], end[0], Phase.NA_MIEJSCU, 100, null, null, null);
    }

    private static double fraction(Segment segment, double clock) {
        if (segment.endSec() == null || segment.endSec() <= segment.startSec()) {
            return 0;
        }
        return Math.clamp((clock - segment.startSec()) / (segment.endSec() - segment.startSec()), 0.0, 1.0);
    }

    // Energia zmienia się w odcinku liniowo w czasie (przybliżenie)
    private static double energyAt(Segment segment, double fraction) {
        return segment.startEnergyKWh() + (segment.endEnergyKWh() - segment.startEnergyKWh()) * fraction;
    }

    // Punkt przebiegu, w którym pojazd jest po pathTime sekundach jazdy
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

    private SimulatedPosition legacyOutboundPosition(RouteEntity route, List<double[]> line, double[] kmAlongLine, LocalDateTime now) {
        double duration = route.getPlannedDurationSeconds();
        double totalKm = kmAlongLine[kmAlongLine.length - 1];
        double clock = simulatedSeconds(route.getStartedAt(), now);
        double chargingSoFar = 0;
        double totalCharging = route.getChargingStops().stream().mapToDouble(stop -> stop.getChargingMinutes() * 60).sum();
        LocalDateTime eta = realTimeAfter(route.getStartedAt(), duration + totalCharging);

        for (RouteChargingStop stop : route.getChargingStops()) {
            double stopKm = kmAlongLine[nearestIndex(line, stop.getLongitude(), stop.getLatitude())];
            double arrivalClock = stopKm / totalKm * duration + chargingSoFar;
            double chargingSeconds = stop.getChargingMinutes() * 60;

            if (clock < arrivalClock) {
                break;
            }
            if (clock < arrivalClock + chargingSeconds) {
                return legacyPosition(route, line, kmAlongLine, stopKm / totalKm, Phase.LADOWANIE, stop.getName(), eta);
            }
            chargingSoFar += chargingSeconds;
        }

        double fraction = (clock - chargingSoFar) / duration;
        return fraction >= 1
                ? legacyPosition(route, line, kmAlongLine, 1, Phase.NA_MIEJSCU, null, null)
                : legacyPosition(route, line, kmAlongLine, fraction, Phase.DO_CELU, null, eta);
    }

    private SimulatedPosition legacyReturnPosition(RouteEntity route, List<double[]> line, double[] kmAlongLine, LocalDateTime now) {
        double fraction = simulatedSeconds(route.getArrivedAt(), now) / route.getPlannedDurationSeconds();
        return fraction >= 1
                ? legacyPosition(route, line, kmAlongLine, 1, Phase.W_BAZIE, null, null)
                : legacyPosition(route, line, kmAlongLine, fraction, Phase.POWROT, null,
                        realTimeAfter(route.getArrivedAt(), route.getPlannedDurationSeconds()));
    }

    private SimulatedPosition legacyPosition(RouteEntity route, List<double[]> line, double[] kmAlongLine, double fraction,
                                             Phase phase, String stationName, LocalDateTime eta) {
        double[] point = pointAtFraction(line, kmAlongLine, fraction);
        return new SimulatedPosition(route.getId(), point[1], point[0], phase, (int) Math.round(fraction * 100), stationName, eta, null);
    }

    private double simulatedSeconds(LocalDateTime from, LocalDateTime now) {
        return Math.max(0, Duration.between(from, now).toMillis() / 1000.0 * drivingSpeed);
    }

    // Rzeczywista godzina, o której upłynie podany czas symulacji (symulacja jest przyspieszona drivingSpeed razy)
    private LocalDateTime realTimeAfter(LocalDateTime from, double simulatedSeconds) {
        return from.plus(Duration.ofMillis((long) (simulatedSeconds / drivingSpeed * 1000)));
    }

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

    private double[] cumulativeKm(List<double[]> line) {
        double[] km = new double[line.size()];
        for (int i = 1; i < line.size(); i++) {
            km[i] = km[i - 1] + haversineKm(line.get(i - 1)[0], line.get(i - 1)[1], line.get(i)[0], line.get(i)[1]);
        }
        return km;
    }

    // Punkty "dł,szer[,sekundy]" oddzielone średnikami
    private List<double[]> parseLine(String geometry) {
        return Arrays.stream(geometry.split(";"))
                .map(point -> Arrays.stream(point.split(",")).mapToDouble(Double::parseDouble).toArray())
                .toList();
    }
}
