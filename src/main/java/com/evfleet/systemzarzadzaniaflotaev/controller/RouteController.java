package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.dto.RouteHistoryDto;
import com.evfleet.systemzarzadzaniaflotaev.model.DriverNotification;
import com.evfleet.systemzarzadzaniaflotaev.model.PlannedRouteCost;
import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteChargingStop;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import com.evfleet.systemzarzadzaniaflotaev.repository.DriverNotificationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ReportRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import com.evfleet.systemzarzadzaniaflotaev.security.SecurityUtils;
import com.evfleet.systemzarzadzaniaflotaev.service.BaseChargingService;
import com.evfleet.systemzarzadzaniaflotaev.service.BatterySimulationService;
import com.evfleet.systemzarzadzaniaflotaev.service.RoutePlanningService;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTrackingService;
import com.evfleet.systemzarzadzaniaflotaev.service.WeatherService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Endpointy planowania, zlecania i przebiegu tras (/api/routes). */
@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteController {

    /** Serwis planowania tras. */
    private final RoutePlanningService routePlanningService;
    /** Repozytorium pojazdów. */
    private final VehicleRepository vehicleRepository;
    /** Repozytorium tras. */
    private final RouteEntityRepository routeEntityRepository;
    /** Repozytorium powiadomień kierowców. */
    private final DriverNotificationRepository driverNotificationRepository;
    /** Repozytorium użytkowników. */
    private final UserRepository userRepository;
    /** Repozytorium zgłoszeń. */
    private final ReportRepository reportRepository;
    /** Serwis pogody. */
    private final WeatherService weatherService;
    /** Serwis symulacji przejazdu. */
    private final RouteTrackingService routeTrackingService;
    /** Serwis symulacji baterii. */
    private final BatterySimulationService batterySimulationService;
    /** Serwis ładowania w bazach. */
    private final BaseChargingService baseChargingService;

    /** Dane zlecenia trasy kierowcy. */
    @Getter
    @Setter
    public static class AssignRouteRequest {
        /** ID kierowcy. */
        private String employeeId;
        /** ID pojazdu. */
        private Long vehicleId;
        /** Numer rejestracyjny pojazdu. */
        private String vehicleRegistrationNumber;
        /** Adres startowy. */
        private String startAddress;
        /** Adres docelowy. */
        private String endAddress;
        /** Dystans w km. */
        private Double distanceKm;
        /** Potrzebna energia w kWh. */
        private Double energyRequiredKWh;
        /** Zasięg pojazdu w km. */
        private Double vehicleRangeKm;
        /** Nazwa bazy powrotu. */
        private String returnBaseName;
        /** Szerokość geograficzna startu. */
        private Double startLat;
        /** Długość geograficzna startu. */
        private Double startLng;
        /** Szerokość geograficzna celu. */
        private Double endLat;
        /** Długość geograficzna celu. */
        private Double endLng;
        /** Postoje na ładowanie. */
        private List<RouteChargingStop> chargingStops;
        /** Koszt z planu trasy. */
        private PlannedRouteCost cost;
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
    @GetMapping("/plan")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<RoutePlanningService.RoutePlanResult> planRoute(
            @RequestParam Long vehicleId,
            @RequestParam double startLon,
            @RequestParam double startLat,
            @RequestParam double endLon,
            @RequestParam double endLat,
            @RequestParam(defaultValue = "15.0") double temperature) {

        RoutePlanningService.RoutePlanResult result = routePlanningService.planRoute(
                vehicleId, startLon, startLat, endLon, endLat, temperature
        );
        return ResponseEntity.ok(result);
    }

    /**
     * Planuje trasę i wybiera najtańszy pojazd z bazy i typu.
     *
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @param baseName nazwa bazy (opcjonalnie)
     * @param vehicleType typ pojazdu (opcjonalnie)
     * @param temperature temperatura w °C (opcjonalnie, domyślnie z pogody)
     * @return plan trasy najtańszym pojazdem albo komunikat błędu
     */
    @GetMapping("/plan-auto")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<?> planRouteAuto(
            @RequestParam double startLon,
            @RequestParam double startLat,
            @RequestParam double endLon,
            @RequestParam double endLat,
            @RequestParam(required = false) String baseName,
            @RequestParam(required = false) VehicleType vehicleType,
            @RequestParam(required = false) Double temperature) {

        // Wybiera dostępne pojazdy z bazy i o danym typie
        List<Vehicle> candidates = vehicleRepository.findAll().stream()
                .filter(v -> baseName == null || normalizeBaseName(baseName).equals(normalizeBaseName(v.getCurrentBase())))
                .filter(v -> vehicleType == null || vehicleType.equals(v.getVehicleType()))
                .filter(RouteController::isAvailable)
                .toList();

        if (candidates.isEmpty()) {
            return ResponseEntity.badRequest().body("Brak dostępnych pojazdów spełniających kryteria.");
        }

        // Wybiera pojazd o najniższym koszcie
        RoutePlanningService.RoutePlanResult result = routePlanningService.planCheapestVehicle(
                candidates, startLon, startLat, endLon, endLat,
                temperature != null ? temperature : weatherService.getCurrentTemperature(startLat, startLon)
        );

        return ResponseEntity.ok(result);
    }

    /**
     * Zleca trasę kierowcy i rezerwuje pojazd.
     *
     * @param request dane zlecenia
     * @return komunikat o wyniku
     */
    @PostMapping("/assign-to-driver")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Transactional
    public ResponseEntity<?> assignRouteToDriver(@RequestBody AssignRouteRequest request) {
        if (request.getEmployeeId() == null || request.getEmployeeId().isEmpty()) {
            return ResponseEntity.badRequest().body("Brak ID kierowcy w żądaniu.");
        }
        if (!isDriver(request.getEmployeeId())) {
            return ResponseEntity.badRequest().body("Wybrany użytkownik nie jest kierowcą.");
        }
        if (!StringUtils.hasText(request.getStartAddress()) || !StringUtils.hasText(request.getEndAddress())) {
            return ResponseEntity.badRequest().body("Brak adresu startowego lub docelowego trasy.");
        }
        // Odrzuca kierowcę z aktywnym zleceniem
        if (routeEntityRepository.existsByEmployeeIdAndStatusIn(request.getEmployeeId(), RouteEntity.ACTIVE_STATUSES)) {
            return ResponseEntity.badRequest().body("Ten kierowca ma już aktywne zlecenie.");
        }

        Vehicle vehicle = request.getVehicleId() == null ? null
                : vehicleRepository.findByIdForUpdate(request.getVehicleId()).filter(RouteController::isAvailable).orElse(null);
        if (vehicle == null) {
            return ResponseEntity.badRequest().body("Wybrany pojazd nie istnieje lub nie jest już dostępny.");
        }
        vehicle.setStatus(VehicleStatus.W_TRASIE);
        vehicleRepository.save(vehicle);

        RouteEntity route = new RouteEntity();
        route.setEmployeeId(request.getEmployeeId());
        route.setVehicleId(request.getVehicleId());
        route.setVehicleRegistrationNumber(request.getVehicleRegistrationNumber());
        route.setStartAddress(request.getStartAddress());
        route.setEndAddress(request.getEndAddress());
        route.setDistanceKm(request.getDistanceKm());
        route.setEnergyRequiredKWh(request.getEnergyRequiredKWh());
        route.setVehicleRangeKm(request.getVehicleRangeKm());
        route.setReturnBaseName(request.getReturnBaseName());
        route.setStartLat(request.getStartLat());
        route.setStartLng(request.getStartLng());
        route.setEndLat(request.getEndLat());
        route.setEndLng(request.getEndLng());
        if (request.getChargingStops() != null) {
            route.setChargingStops(request.getChargingStops());
        }
        route.setPlannedCost(request.getCost());
        route.setStatus(RouteEntity.STATUS_ASSIGNED);

        routeEntityRepository.save(route);

        DriverNotification notification = new DriverNotification();
        notification.setEmployeeId(route.getEmployeeId());
        notification.setRouteId(route.getId());
        notification.setVehicleRegistration(route.getVehicleRegistrationNumber());
        notification.setDescription("Zlecono Ci nową trasę: " + route.getStartAddress() + " → " + route.getEndAddress());
        driverNotificationRepository.save(notification);

        return ResponseEntity.ok("Trasa została pomyślnie zlecona kierowcy.");
    }

    /**
     * Zwraca aktywne zlecenia.
     *
     * @return aktywne zlecenia
     */
    @GetMapping("/active")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<RouteEntity>> getActiveRoutes() {
        return ResponseEntity.ok(routeEntityRepository.findByStatusInOrderByIdDesc(RouteEntity.ACTIVE_STATUSES));
    }

    /**
     * Zwraca symulowane pozycje kierowców w trasie.
     *
     * @return pozycje kierowców
     */
    @GetMapping("/positions")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<RouteTrackingService.SimulatedPosition>> getDriverPositions() {
        LocalDateTime now = LocalDateTime.now();
        return ResponseEntity.ok(routeEntityRepository.findByStatusInOrderByIdDesc(List.of(RouteEntity.STATUS_IN_PROGRESS)).stream()
                .flatMap(route -> routeTrackingService.getPosition(route, now).stream())
                .toList());
    }

    /**
     * Zwraca trasę i pozycję dla panelu kierowcy.
     *
     * @param id ID trasy
     * @return trasa i pozycja albo 404
     */
    @GetMapping("/{id}/tracking")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<RouteTrackingService.RouteTracking> getRouteTracking(@PathVariable Long id) {
        return findOwnRoute(id)
                .filter(route -> RouteEntity.STATUS_IN_PROGRESS.equals(route.getStatus()))
                .flatMap(route -> routeTrackingService.getTracking(route, LocalDateTime.now()))
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Położenie kierowcy przy starcie trasy.
     *
     * @param latitude szerokość geograficzna kierowcy
     * @param longitude długość geograficzna kierowcy
     */
    public record StartRouteRequest(Double latitude, Double longitude) {
    }

    /**
     * Rozpoczyna trasę po odbiorze pojazdu.
     *
     * @param id ID trasy
     * @param request położenie kierowcy (opcjonalnie)
     * @return rozpoczęta trasa albo komunikat błędu
     */
    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('DRIVER')")
    @Transactional
    public ResponseEntity<?> startRoute(@PathVariable Long id, @RequestBody(required = false) StartRouteRequest request) {
        RouteEntity route = findOwnRoute(id).orElse(null);
        if (route == null) {
            return ResponseEntity.notFound().build();
        }
        if (!RouteEntity.STATUS_ASSIGNED.equals(route.getStatus())) {
            return ResponseEntity.status(409).body("Tej trasy nie można już rozpocząć.");
        }

        Vehicle vehicle = vehicleRepository.findByIdForUpdate(route.getVehicleId()).orElse(null);
        if (vehicle == null || Boolean.TRUE.equals(vehicle.getIsBlocked())) {
            return ResponseEntity.status(409).body("Przypisany pojazd jest niedostępny. Skontaktuj się z menedżerem.");
        }
        vehicle.setStatus(VehicleStatus.W_TRASIE);
        vehicleRepository.save(vehicle);

        // Tworzy oś czasu symulacji przejazdu
        double temperature = weatherService.getCurrentTemperature(route.getStartLat(), route.getStartLng());
        routeTrackingService.recordOutboundPath(route, vehicle, temperature,
                request != null ? request.latitude() : null, request != null ? request.longitude() : null);
        route.setStatus(RouteEntity.STATUS_IN_PROGRESS);
        route.setStartedAt(LocalDateTime.now());
        notifyManagers(route, "Rozpoczęto trasę " + describeRoute(route));
        return ResponseEntity.ok(routeEntityRepository.save(route));
    }

    /**
     * Zapisuje dojazd do celu i wyznacza powrót do bazy.
     *
     * @param id ID trasy
     * @return trasa po dojeździe albo komunikat błędu
     */
    @PostMapping("/{id}/arrive")
    @PreAuthorize("hasRole('DRIVER')")
    @Transactional
    public ResponseEntity<?> arriveAtDestination(@PathVariable Long id) {
        RouteEntity route = findOwnRoute(id).orElse(null);
        if (route == null) {
            return ResponseEntity.notFound().build();
        }
        if (!RouteEntity.STATUS_IN_PROGRESS.equals(route.getStatus()) || route.getArrivedAt() != null) {
            return ResponseEntity.status(409).body("Nie można zgłosić dojazdu dla tej trasy.");
        }

        double temperature = weatherService.getCurrentTemperature(route.getEndLat(), route.getEndLng());
        double chargedKWh = route.getChargingStops().stream().mapToDouble(RouteChargingStop::getChargeKWh).sum();
        route.setArrivedAt(LocalDateTime.now());
        vehicleRepository.findByIdForUpdate(route.getVehicleId()).ifPresent(vehicle -> {
            // Ustawia baterię i przebieg po dojeździe
            routeTrackingService.outboundResult(route).ifPresentOrElse(
                    result -> batterySimulationService.applySimulatedDrive(vehicle, result[0], result[1]),
                    () -> batterySimulationService.applyDrive(vehicle, route.getDistanceKm(), temperature, chargedKWh));
            routeTrackingService.recordReturnPath(route, vehicle, temperature);
            vehicleRepository.save(vehicle);
        });
        notifyManagers(route, "Dotarcie do celu na trasie " + describeRoute(route));
        return ResponseEntity.ok(routeEntityRepository.save(route));
    }

    /**
     * Zwraca zakończone trasy zalogowanego kierowcy.
     *
     * @return zakończone trasy kierowcy
     */
    @GetMapping("/history")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<List<RouteHistoryDto>> getRouteHistory() {
        String employeeId = String.valueOf(SecurityUtils.getCurrentUserId());
        List<RouteHistoryDto> history = routeEntityRepository
                .findTop10ByEmployeeIdAndStatusOrderByIdDesc(employeeId, RouteEntity.STATUS_FINISHED).stream()
                .map(route -> new RouteHistoryDto(route.getId(), route.getStartAddress(), route.getEndAddress(), route.getDrivingMinutes()))
                .toList();
        return ResponseEntity.ok(history);
    }

    /**
     * Kończy trasę po zwrocie pojazdu do bazy.
     *
     * @param id ID trasy
     * @return zakończona trasa albo komunikat błędu
     */
    @PostMapping("/{id}/finish")
    @PreAuthorize("hasRole('DRIVER')")
    @Transactional
    public ResponseEntity<?> finishRoute(@PathVariable Long id) {
        RouteEntity route = findOwnRoute(id).orElse(null);
        if (route == null) {
            return ResponseEntity.notFound().build();
        }
        if (!RouteEntity.STATUS_IN_PROGRESS.equals(route.getStatus())) {
            return ResponseEntity.status(409).body("Tej trasy nie można zakończyć.");
        }
        if (route.getArrivedAt() == null) {
            return ResponseEntity.status(409).body("Najpierw zgłoś dojazd do celu.");
        }

        // Ustawia baterię, przebieg i bazę po powrocie
        double temperature = weatherService.getCurrentTemperature(route.getStartLat(), route.getStartLng());
        vehicleRepository.findByIdForUpdate(route.getVehicleId()).ifPresent(vehicle -> {
            routeTrackingService.returnResult(route).ifPresentOrElse(
                    result -> batterySimulationService.applySimulatedDrive(vehicle, result[0], result[1]),
                    () -> batterySimulationService.applyDrive(vehicle, route.getDistanceKm(), temperature, 0));
            if (StringUtils.hasText(route.getReturnBaseName())) {
                vehicle.setCurrentBase(route.getReturnBaseName());
            }
            // Ładuje pojazd albo dodaje go do kolejki
            baseChargingService.handleReturnedVehicle(vehicle);
            vehicleRepository.save(vehicle);
        });

        route.setStatus(RouteEntity.STATUS_FINISHED);
        notifyManagers(route, "Pojazd wrócił do bazy " + route.getReturnBaseName() + " po trasie " + describeRoute(route));
        return ResponseEntity.ok(routeEntityRepository.save(route));
    }

    /**
     * Zwraca opis trasy "start → cel".
     *
     * @param route trasa
     * @return opis trasy
     */
    private static String describeRoute(RouteEntity route) {
        return route.getStartAddress() + " → " + route.getEndAddress();
    }

    /**
     * Zapisuje powiadomienie dla menedżera.
     *
     * @param route trasa
     * @param event opis zdarzenia
     */
    private void notifyManagers(RouteEntity route, String event) {
        User driver = SecurityUtils.getCurrentUser();
        String driverName = driver.getFirstName() + " " + driver.getLastName() + " (ID: " + driver.getId() + ")";
        reportRepository.save(Report.builder()
                .description(event + ". Kierowca: " + driverName)
                .type(Report.TYPE_ROUTE_STATUS)
                .employeeId(route.getEmployeeId())
                .vehicleRegistration(route.getVehicleRegistrationNumber())
                .build());
    }

    /**
     * Anuluje nierozpoczęte zlecenie i zwalnia pojazd.
     *
     * @param id ID trasy
     * @return anulowana trasa albo komunikat błędu
     */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Transactional
    public ResponseEntity<?> cancelRoute(@PathVariable Long id) {
        RouteEntity route = routeEntityRepository.findById(id).orElse(null);
        if (route == null) {
            return ResponseEntity.notFound().build();
        }
        if (!RouteEntity.STATUS_ASSIGNED.equals(route.getStatus())) {
            return ResponseEntity.status(409).body("Można anulować tylko trasę, której kierowca jeszcze nie rozpoczął.");
        }

        vehicleRepository.findByIdForUpdate(route.getVehicleId()).ifPresent(vehicle -> {
            vehicle.setStatus(VehicleStatus.DOSTEPNY);
            vehicleRepository.save(vehicle);
        });
        route.setStatus(RouteEntity.STATUS_CANCELLED);
        routeEntityRepository.save(route);

        DriverNotification notification = new DriverNotification();
        notification.setEmployeeId(route.getEmployeeId());
        notification.setRouteId(route.getId());
        notification.setVehicleRegistration(route.getVehicleRegistrationNumber());
        notification.setType("ANULOWANIE_TRASY");
        notification.setDescription("Anulowano zleconą trasę: " + route.getStartAddress() + " → " + route.getEndAddress());
        driverNotificationRepository.save(notification);

        return ResponseEntity.ok(route);
    }

    /**
     * Zwraca trasę, jeśli należy do zalogowanego kierowcy.
     *
     * @param id ID trasy
     * @return trasa kierowcy albo pusty wynik
     */
    private Optional<RouteEntity> findOwnRoute(Long id) {
        String currentEmployeeId = String.valueOf(SecurityUtils.getCurrentUserId());
        return routeEntityRepository.findById(id).filter(route -> currentEmployeeId.equals(route.getEmployeeId()));
    }

    /**
     * Sprawdza, czy pojazd jest dostępny i niezablokowany.
     *
     * @param vehicle pojazd
     * @return true, jeśli pojazd jest dostępny
     */
    private static boolean isAvailable(Vehicle vehicle) {
        return vehicle.getStatus() == VehicleStatus.DOSTEPNY
                && (vehicle.getIsBlocked() == null || !vehicle.getIsBlocked());
    }

    /**
     * Ujednolica nazwę bazy (bez przedrostka "Baza").
     *
     * @param name nazwa bazy
     * @return nazwa bez przedrostka, małymi literami
     */
    private static String normalizeBaseName(String name) {
        if (name == null) {
            return "";
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return normalized.startsWith("baza ") ? normalized.substring("baza ".length()).trim() : normalized;
    }

    /**
     * Sprawdza, czy użytkownik jest kierowcą.
     *
     * @param employeeId ID użytkownika
     * @return true, jeśli użytkownik jest kierowcą
     */
    private boolean isDriver(String employeeId) {
        try {
            return userRepository.findById(Long.valueOf(employeeId))
                    .filter(user -> user.getRole() == Role.DRIVER)
                    .isPresent();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Zwraca ostatnią trasę kierowcy.
     *
     * @param employeeId ID kierowcy
     * @return ostatnia trasa albo komunikat błędu
     */
    @GetMapping("/last")
    public ResponseEntity<?> getLastRouteForDriver(@RequestParam String employeeId) {
        User currentUser = SecurityUtils.getCurrentUser();
        if (currentUser.getRole() == Role.DRIVER && !String.valueOf(currentUser.getId()).equals(employeeId)) {
            return ResponseEntity.status(403).body("Brak dostępu do tras innego kierowcy.");
        }

        Optional<RouteEntity> routeOpt = routeEntityRepository.findTopByEmployeeIdOrderByIdDesc(employeeId);
        if (routeOpt.isPresent()) {
            return ResponseEntity.ok(routeOpt.get());
        }
        return ResponseEntity.status(404).body("Brak przypisanych tras.");
    }
}