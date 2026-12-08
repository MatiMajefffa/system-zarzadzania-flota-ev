package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.PlannedRouteCost;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteChargingStop;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteSettlement;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Segment;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Type;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Rozlicza zakończone trasy: dystans, energia, czas pracy i koszty. */
@Slf4j
@Service
@RequiredArgsConstructor
public class RouteSettlementService {

    private final RouteTrackingService routeTrackingService;
    private final SimulationClockService clock;
    private final RouteCostModel costModel;
    private final RouteEntityRepository routeRepository;

    /**
     * Wylicza i zapisuje w trasie jej rozliczenie.
     *
     * @param route zakończona trasa
     */
    public void settle(RouteEntity route) {
        route.setSettlement(calculate(route, true));
    }

    /**
     * Rozlicza trasę z symulacji floty: czas pracy wprost z osi czasu.
     *
     * @param route zakończona trasa z osią czasu
     */
    public void settleFromTimeline(RouteEntity route) {
        route.setSettlement(calculate(route, false));
    }

    /**
     * Rozlicza zakończone trasy bez rozliczenia albo bez czasu pracy.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void settleMissing() {
        List<RouteEntity> routes = new ArrayList<>(
                routeRepository.findByStatusAndSettlementTotalCostPlnIsNull(RouteEntity.STATUS_FINISHED));
        // Trasy rozliczone bez czasu pracy (wersja bez szacunku czasu)
        routes.addAll(routeRepository.findByStatusAndSettlementWorkMinutes(RouteEntity.STATUS_FINISHED, 0.0));
        routes.forEach(this::settle);
        routeRepository.saveAll(routes);
        if (!routes.isEmpty()) {
            log.info("Rozliczono {} wcześniej zakończonych tras", routes.size());
        }
    }

    /**
     * Wylicza rozliczenie trasy z osi czasu albo z kosztu planowanego.
     *
     * @param route trasa
     * @return rozliczenie trasy
     */
    public RouteSettlement calculate(RouteEntity route) {
        return calculate(route, true);
    }

    /**
     * Wylicza rozliczenie trasy.
     *
     * @param route trasa
     * @param useClock czy liczyć czas pracy z zegara symulacji na żywo
     * @return rozliczenie trasy
     */
    private RouteSettlement calculate(RouteEntity route, boolean useClock) {
        RouteSettlement settlement = routeTrackingService.getTimeline(route)
                .map(timeline -> fromTimeline(route, timeline))
                .orElseGet(() -> fromPlan(route));

        // Czas pracy: od odbioru do zwrotu auta (albo do dojazdu, gdy brak zwrotu) w czasie symulacji
        LocalDateTime workEnd = route.getFinishedAt() != null ? route.getFinishedAt() : route.getArrivedAt();
        if (useClock && route.getStartedAt() != null && workEnd != null
                && (route.getFinishedAt() != null || settlement.getWorkMinutes() <= 0)) {
            settlement.setWorkMinutes(round(clock.simulatedSeconds(route.getStartedAt(), workEnd) / 60));
        }
        // Bez osi czasu: jazda to czas pracy minus ładowanie
        if (settlement.getDrivingMinutes() <= 0) {
            settlement.setDrivingMinutes(round(Math.max(0, settlement.getWorkMinutes() - settlement.getChargingMinutes())));
        }

        double depotCost = settlement.getDepotKWh() * costModel.getDepotEnergyPrice();
        double driverCost = costModel.timeCost(settlement.getWorkMinutes());
        settlement.setDepotEnergyCostPln(round(depotCost));
        settlement.setDriverCostPln(round(driverCost));
        settlement.setTotalCostPln(round(depotCost + settlement.getPublicChargingCostPln() + driverCost));
        return settlement;
    }

    /**
     * Wylicza dystans, energię i czasy z osi czasu przejazdu.
     *
     * @param route trasa
     * @param timeline oś czasu
     * @return rozliczenie bez kosztów bazy i kierowcy
     */
    private RouteSettlement fromTimeline(RouteEntity route, RouteTimeline timeline) {
        double distanceKm = 0;
        double usedKWh = 0;
        double publicKWh = 0;
        double publicCost = 0;
        double drivingSec = 0;
        double chargingSec = 0;
        double endSec = 0;
        int stopIndex = 0;
        List<RouteChargingStop> stops = route.getChargingStops();

        for (Segment segment : timeline.segments()) {
            double duration = segment.endSec() != null ? segment.endSec() - segment.startSec() : 0;
            endSec = Math.max(endSec, segment.endSec() != null ? segment.endSec() : segment.startSec());
            switch (segment.type()) {
                case DRIVE, RETURN -> {
                    distanceKm += segment.distanceKm();
                    usedKWh += segment.startEnergyKWh() - segment.endEnergyKWh();
                    drivingSec += duration;
                }
                case WAIT -> chargingSec += duration;
                case CHARGE -> {
                    // Cena z postoju w planie, w tej samej kolejności
                    double charged = segment.endEnergyKWh() - segment.startEnergyKWh();
                    Double price = stopIndex < stops.size() ? stops.get(stopIndex).getPricePerKWh() : null;
                    publicKWh += charged;
                    publicCost += charged * costModel.publicPrice(price);
                    chargingSec += duration;
                    stopIndex++;
                }
                case AT_DESTINATION -> { }
            }
        }

        // Bez zapisanego powrotu: doliczamy dystans i energię jak w drodze do celu
        boolean hasReturn = timeline.segments().stream().anyMatch(segment -> segment.type() == Type.RETURN);
        if (!hasReturn && route.getDistanceKm() != null) {
            double ratio = distanceKm > 0 ? usedKWh / distanceKm : 0;
            distanceKm += route.getDistanceKm();
            usedKWh += route.getDistanceKm() * ratio;
        }

        RouteSettlement settlement = new RouteSettlement();
        settlement.setDistanceKm(round(distanceKm));
        settlement.setEnergyKWh(round(usedKWh));
        settlement.setPublicKWh(round(publicKWh));
        settlement.setDepotKWh(round(Math.max(0, usedKWh - publicKWh)));
        settlement.setPublicChargingCostPln(round(publicCost));
        settlement.setDrivingMinutes(round(drivingSec / 60));
        settlement.setChargingMinutes(round(chargingSec / 60));
        settlement.setWorkMinutes(round(endSec / 60));
        return settlement;
    }

    /**
     * Wylicza rozliczenie z kosztu planowanego, gdy brak osi czasu.
     *
     * @param route trasa
     * @return rozliczenie bez kosztów bazy i kierowcy
     */
    private RouteSettlement fromPlan(RouteEntity route) {
        PlannedRouteCost plan = Optional.ofNullable(route.getPlannedCost()).orElseGet(PlannedRouteCost::new);
        double oneWayKm = Optional.ofNullable(route.getDistanceKm()).orElse(0.0);
        double publicKWh = Optional.ofNullable(plan.getPublicKWh()).orElse(0.0);
        double depotKWh = Optional.ofNullable(plan.getDepotKWh())
                .orElse(2 * Optional.ofNullable(route.getEnergyRequiredKWh()).orElse(0.0));
        double timeCost = Optional.ofNullable(plan.getTimeCostPln()).orElse(0.0);
        double chargingMinutes = route.getChargingStops().stream().mapToDouble(RouteChargingStop::getChargingMinutes).sum();
        double workMinutes = costModel.getDriverCostPerMinute() > 0 ? timeCost / costModel.getDriverCostPerMinute() : 0;

        RouteSettlement settlement = new RouteSettlement();
        settlement.setDistanceKm(round(2 * oneWayKm));
        settlement.setEnergyKWh(round(depotKWh + publicKWh));
        settlement.setPublicKWh(round(publicKWh));
        settlement.setDepotKWh(round(depotKWh));
        settlement.setPublicChargingCostPln(round(Optional.ofNullable(plan.getPublicChargingCostPln()).orElse(0.0)));
        settlement.setChargingMinutes(round(chargingMinutes));
        settlement.setDrivingMinutes(round(Math.max(0, workMinutes - chargingMinutes)));
        settlement.setWorkMinutes(round(workMinutes));
        return settlement;
    }

    /**
     * Zaokrągla do dwóch miejsc po przecinku.
     *
     * @param value wartość
     * @return wartość zaokrąglona
     */
    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
