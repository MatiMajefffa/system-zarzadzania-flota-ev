package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.PlannedRouteCost;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteChargingStop;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteSettlement;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Segment;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Type;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Testy jednostkowe rozliczania zakończonych tras. */
@DisplayName("RouteSettlementService – rozliczenie trasy")
class RouteSettlementServiceTest {

    /** Atrapa serwisu śledzenia (źródło osi czasu). */
    private RouteTrackingService tracking;
    /** Atrapa zegara symulacji. */
    private SimulationClockService clock;
    /** Testowany serwis. */
    private RouteSettlementService service;

    /** Tworzy serwis z modelem kosztu jak w konfiguracji aplikacji. */
    @BeforeEach
    void setUp() {
        tracking = mock(RouteTrackingService.class);
        clock = mock(SimulationClockService.class);
        service = new RouteSettlementService(tracking, clock, new RouteCostModel(0.90, 2.40, 60, 20, 2.0),
                mock(RouteEntityRepository.class));
    }

    /**
     * Tworzy odcinek osi czasu.
     *
     * @param type rodzaj odcinka
     * @param startSec początek [s]
     * @param endSec koniec [s]
     * @param startKWh energia na początku
     * @param endKWh energia na końcu
     * @param km dystans
     * @return odcinek
     */
    private static Segment segment(Type type, double startSec, double endSec, double startKWh, double endKWh, double km) {
        return new Segment(type, startSec, endSec, 0, 0, startKWh, endKWh, km, null, null);
    }

    /**
     * Tworzy trasę z jednym postojem ładowania w cenie 2 zł/kWh.
     *
     * @return trasa
     */
    private static RouteEntity routeWithStop() {
        RouteEntity route = new RouteEntity();
        route.setDistanceKm(100.0);
        RouteChargingStop stop = new RouteChargingStop();
        stop.setPricePerKWh(2.0);
        stop.setChargingMinutes(20);
        route.getChargingStops().add(stop);
        return route;
    }

    /** Sprawdza rozliczenie z osi czasu: dystans, energia, czasy i koszty. */
    @Test
    @DisplayName("T-ROZ-01: rozliczenie z osi czasu (jazda, ładowanie, postój, powrót)")
    void settlementFromTimeline() {
        RouteEntity route = routeWithStop();
        RouteTimeline timeline = new RouteTimeline(77, List.of(
                segment(Type.DRIVE, 0, 3600, 80, 60, 100),
                segment(Type.CHARGE, 3600, 4800, 60, 80, 0),
                segment(Type.AT_DESTINATION, 4800, 5700, 80, 80, 0),
                segment(Type.RETURN, 5700, 9300, 80, 50, 100)));
        when(tracking.getTimeline(any())).thenReturn(Optional.of(timeline));

        service.settleFromTimeline(route);
        RouteSettlement s = route.getSettlement();

        assertThat(s.getDistanceKm()).isEqualTo(200.0);
        assertThat(s.getEnergyKWh()).isEqualTo(50.0);
        assertThat(s.getPublicKWh()).isEqualTo(20.0);
        assertThat(s.getDepotKWh()).isEqualTo(30.0);
        assertThat(s.getPublicChargingCostPln()).isEqualTo(40.0);
        assertThat(s.getDrivingMinutes()).isEqualTo(120.0);
        assertThat(s.getChargingMinutes()).isEqualTo(20.0);
        assertThat(s.getWorkMinutes()).isEqualTo(155.0);
        assertThat(s.getDepotEnergyCostPln()).isEqualTo(27.0);
        assertThat(s.getDriverCostPln()).isEqualTo(155.0);
    }

    /** Sprawdza, że koszt całkowity to suma trzech składników. */
    @Test
    @DisplayName("T-ROZ-02: koszt całkowity = energia w bazie + stacje publiczne + kierowca")
    void totalCostIsSumOfParts() {
        RouteEntity route = routeWithStop();
        when(tracking.getTimeline(any())).thenReturn(Optional.of(new RouteTimeline(77, List.of(
                segment(Type.DRIVE, 0, 3600, 80, 60, 100),
                segment(Type.CHARGE, 3600, 4800, 60, 80, 0),
                segment(Type.RETURN, 4800, 8400, 80, 50, 100)))));

        RouteSettlement s = service.calculate(route);

        assertThat(s.getTotalCostPln())
                .isEqualTo(s.getDepotEnergyCostPln() + s.getPublicChargingCostPln() + s.getDriverCostPln());
    }

    /** Sprawdza doliczenie powrotu, gdy oś czasu kończy się u celu. */
    @Test
    @DisplayName("T-ROZ-03: oś czasu bez powrotu → powrót doliczany jak droga do celu")
    void missingReturnIsEstimated() {
        RouteEntity route = new RouteEntity();
        route.setDistanceKm(100.0);
        when(tracking.getTimeline(any())).thenReturn(Optional.of(new RouteTimeline(77, List.of(
                segment(Type.DRIVE, 0, 3600, 80, 60, 100)))));

        RouteSettlement s = service.calculate(route);

        assertThat(s.getDistanceKm()).isEqualTo(200.0);
        assertThat(s.getEnergyKWh()).isEqualTo(40.0);
    }

    /** Sprawdza rozliczenie z kosztu planowanego, gdy brak osi czasu. */
    @Test
    @DisplayName("T-ROZ-04: brak osi czasu → rozliczenie z planu trasy")
    void settlementFromPlan() {
        RouteEntity route = new RouteEntity();
        route.setDistanceKm(50.0);
        PlannedRouteCost plan = new PlannedRouteCost();
        plan.setDepotKWh(20.0);
        plan.setPublicKWh(0.0);
        plan.setTimeCostPln(120.0);
        route.setPlannedCost(plan);
        when(tracking.getTimeline(any())).thenReturn(Optional.empty());

        RouteSettlement s = service.calculate(route);

        assertThat(s.getDistanceKm()).isEqualTo(100.0);
        assertThat(s.getEnergyKWh()).isEqualTo(20.0);
        assertThat(s.getWorkMinutes()).isEqualTo(120.0);
        assertThat(s.getDepotEnergyCostPln()).isEqualTo(18.0);
        assertThat(s.getDriverCostPln()).isEqualTo(120.0);
        assertThat(s.getTotalCostPln()).isEqualTo(138.0);
    }

    /** Sprawdza czas pracy liczony zegarem symulacji od odbioru do zwrotu auta. */
    @Test
    @DisplayName("T-ROZ-05: czas pracy z zegara symulacji (odbiór → zwrot auta)")
    void workTimeFromClock() {
        RouteEntity route = new RouteEntity();
        route.setDistanceKm(50.0);
        route.setStartedAt(LocalDateTime.of(2026, 12, 1, 8, 0));
        route.setFinishedAt(LocalDateTime.of(2026, 12, 1, 8, 12));
        when(tracking.getTimeline(any())).thenReturn(Optional.empty());
        when(clock.simulatedSeconds(route.getStartedAt(), route.getFinishedAt())).thenReturn(7200.0);

        RouteSettlement s = service.calculate(route);

        assertThat(s.getWorkMinutes()).isEqualTo(120.0);
        assertThat(s.getDriverCostPln()).isEqualTo(120.0);
    }
}
