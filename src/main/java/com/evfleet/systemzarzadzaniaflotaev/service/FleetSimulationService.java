package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.exception.RouteNotFeasibleException;
import com.evfleet.systemzarzadzaniaflotaev.model.BaseLocation;
import com.evfleet.systemzarzadzaniaflotaev.model.PlannedRouteCost;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteChargingStop;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.RoutePhoto;
import com.evfleet.systemzarzadzaniaflotaev.model.SimulationAddress;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import com.evfleet.systemzarzadzaniaflotaev.repository.BaseLocationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RoutePhotoRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import com.evfleet.systemzarzadzaniaflotaev.service.RouteTimeline.Type;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Symuluje pracę floty przez wiele dni: generuje zlecenia, przydziela kierowców i auta,
 * wyznacza przejazdy, ładowanie w bazie i rozlicza trasy. Wynik zastępuje dane w bazie.
 */
@Slf4j
@Service
public class FleetSimulationService {

    /** Najdłuższy okres symulacji w dniach. */
    public static final int MAX_DAYS = 200;

    private final RoutePlanningService planningService;
    private final RouteTrackingService trackingService;
    private final RouteSettlementService settlementService;
    private final BatterySimulationService batteryService;
    private final WeatherService weatherService;
    private final SimulationAddressPool addressPool;
    private final SimulationPhotoGenerator photoGenerator;
    private final SimulationEventRecorder eventRecorder;
    private final RoutePhotoRepository photoRepository;
    private final RouteEntityRepository routeRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final BaseLocationRepository baseRepository;
    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;
    private final Settings settings;

    /** Czy symulacja właśnie trwa. */
    private final AtomicBoolean running = new AtomicBoolean(false);
    /** Stan ostatniej symulacji. */
    private volatile SimulationStatus status = SimulationStatus.idle();
    /** Od tej chwili trasy dostają zdjęcia odbioru i zwrotu. */
    private volatile LocalDateTime photosFrom = LocalDateTime.MAX;
    /** Od tej chwili trasy dostają powiadomienia o zleceniu i statusach. */
    private volatile LocalDateTime routeEventsFrom = LocalDateTime.MAX;
    /** Od tej chwili zdarzenia są nieprzeczytane (ostatni dzień symulacji). */
    private volatile LocalDateTime unreadFrom = LocalDateTime.MAX;

    /**
     * Parametry scenariusza symulacji.
     *
     * @param addressPoolSize liczba adresów w puli
     * @param weekdayOrdersMin najmniej zleceń na bazę w dniu roboczym
     * @param weekdayOrdersMax najwięcej zleceń na bazę w dniu roboczym
     * @param saturdayOrdersMin najmniej zleceń na bazę w sobotę
     * @param saturdayOrdersMax najwięcej zleceń na bazę w sobotę
     * @param ordersFromHour godzina pierwszych zleceń
     * @param ordersToHour godzina ostatnich zleceń
     * @param shiftStartHour najwcześniejszy początek zmiany
     * @param shiftMinHours najkrótsza zmiana kierowcy [h]
     * @param shiftMaxHours najdłuższa zmiana kierowcy [h]
     * @param threads liczba baz liczonych równolegle
     * @param destinationStopMinutes postój u klienta [min]
     * @param photoDays liczba ostatnich dni, dla których powstają zdjęcia odbioru i zwrotu
     * @param routeEventDays liczba ostatnich dni z powiadomieniami o zleceniu i statusach tras
     */
    public record Settings(int addressPoolSize, int weekdayOrdersMin, int weekdayOrdersMax, int saturdayOrdersMin,
                           int saturdayOrdersMax, int ordersFromHour, int ordersToHour, int shiftStartHour,
                           double shiftMinHours, double shiftMaxHours, int threads, int destinationStopMinutes,
                           int photoDays, int routeEventDays) {
    }

    /**
     * Stan symulacji dla panelu.
     *
     * @param running czy symulacja trwa
     * @param phase etap
     * @param progressPercent postęp [%]
     * @param days liczba symulowanych dni
     * @param from pierwszy dzień
     * @param to ostatni dzień
     * @param ordersCreated utworzone zlecenia
     * @param routesFinished zrealizowane trasy
     * @param ordersNotServed zlecenia niezrealizowane do końca okresu
     * @param ordersInfeasible zlecenia, których żadne auto nie przejedzie
     * @param startedAt początek symulacji
     * @param finishedAt koniec symulacji
     * @param error opis błędu
     */
    public record SimulationStatus(boolean running, String phase, int progressPercent, int days, LocalDate from, LocalDate to,
                                   int ordersCreated, int routesFinished, int ordersNotServed, int ordersInfeasible,
                                   LocalDateTime startedAt, LocalDateTime finishedAt, String error) {
        /**
         * Zwraca stan przed pierwszą symulacją.
         *
         * @return stan bezczynny
         */
        static SimulationStatus idle() {
            return new SimulationStatus(false, "Brak", 0, 0, null, null, 0, 0, 0, 0, null, null, null);
        }
    }

    /** Zlecenie klienta w symulacji. */
    private static final class Order {
        /** Chwila przyjęcia zlecenia. */
        final LocalDateTime createdAt;
        /** Wymagana klasa auta. */
        final VehicleType type;
        /** Adres docelowy. */
        final SimulationAddress address;

        /**
         * Tworzy zlecenie.
         *
         * @param createdAt chwila przyjęcia
         * @param type klasa auta
         * @param address adres docelowy
         */
        Order(LocalDateTime createdAt, VehicleType type, SimulationAddress address) {
            this.createdAt = createdAt;
            this.type = type;
            this.address = address;
        }
    }

    /** Kierowca w symulacji. */
    private static final class SimDriver {
        /** Konto kierowcy. */
        final User user;
        /** Od kiedy kierowca jest wolny. */
        LocalDateTime freeAt = LocalDateTime.MIN;
        /** Początek zmiany w bieżącym dniu. */
        LocalDateTime shiftStart;
        /** Koniec zmiany w bieżącym dniu. */
        LocalDateTime shiftEnd;
        /** Minuty pracy w bieżącym dniu. */
        double workedMinutes;

        /**
         * Tworzy kierowcę symulacji.
         *
         * @param user konto kierowcy
         */
        SimDriver(User user) {
            this.user = user;
        }
    }

    /** Auto w symulacji. */
    private static final class SimVehicle {
        /** Stan auta (kopia, zapisywana po symulacji). */
        final Vehicle vehicle;
        /** Od kiedy auto jest dostępne. */
        LocalDateTime availableAt = LocalDateTime.MIN;

        /**
         * Tworzy auto symulacji.
         *
         * @param vehicle stan auta
         */
        SimVehicle(Vehicle vehicle) {
            this.vehicle = vehicle;
        }
    }

    /**
     * Stan jednej bazy w trakcie symulacji.
     *
     * @param chargers chwile zwolnienia ładowarek
     * @param random generator losowy bazy
     * @param drivers konta kierowców bazy
     */
    private record BaseRun(LocalDateTime[] chargers, Random random, List<User> drivers) {
    }

    /** Liczniki jednego przebiegu. */
    private static final class Counters {
        /** Utworzone zlecenia. */
        final AtomicInteger created = new AtomicInteger();
        /** Zrealizowane trasy. */
        final AtomicInteger finished = new AtomicInteger();
        /** Niezrealizowane zlecenia. */
        final AtomicInteger notServed = new AtomicInteger();
        /** Zlecenia niewykonalne. */
        final AtomicInteger infeasible = new AtomicInteger();
        /** Policzone dni baz. */
        final AtomicInteger baseDaysDone = new AtomicInteger();
    }

    /**
     * Tworzy usługę symulacji floty.
     *
     * @param planningService planowanie tras i wybór auta
     * @param trackingService oś czasu przejazdu
     * @param settlementService rozliczanie tras
     * @param batteryService model baterii
     * @param weatherService temperatury
     * @param addressPool pula adresów
     * @param photoGenerator generator zdjęć odbioru i zwrotu
     * @param eventRecorder zapis powiadomień i zgłoszeń
     * @param photoRepository repozytorium zdjęć tras
     * @param routeRepository repozytorium tras
     * @param vehicleRepository repozytorium aut
     * @param userRepository repozytorium użytkowników
     * @param baseRepository repozytorium baz
     * @param entityManager menedżer encji
     * @param transactionTemplate szablon transakcji
     * @param addressPoolSize liczba adresów w puli
     * @param weekdayOrdersMin najmniej zleceń na bazę w dniu roboczym
     * @param weekdayOrdersMax najwięcej zleceń na bazę w dniu roboczym
     * @param saturdayOrdersMin najmniej zleceń na bazę w sobotę
     * @param saturdayOrdersMax najwięcej zleceń na bazę w sobotę
     * @param ordersFromHour godzina pierwszych zleceń
     * @param ordersToHour godzina ostatnich zleceń
     * @param shiftStartHour najwcześniejszy początek zmiany
     * @param shiftMinHours najkrótsza zmiana [h]
     * @param shiftMaxHours najdłuższa zmiana [h]
     * @param threads liczba baz liczonych równolegle
     * @param destinationStopMinutes postój u klienta [min]
     * @param photoDays liczba ostatnich dni ze zdjęciami
     * @param routeEventDays liczba ostatnich dni z powiadomieniami o trasach
     */
    public FleetSimulationService(RoutePlanningService planningService, RouteTrackingService trackingService,
                                  RouteSettlementService settlementService, BatterySimulationService batteryService,
                                  WeatherService weatherService, SimulationAddressPool addressPool,
                                  SimulationPhotoGenerator photoGenerator, SimulationEventRecorder eventRecorder,
                                  RoutePhotoRepository photoRepository,
                                  RouteEntityRepository routeRepository, VehicleRepository vehicleRepository,
                                  UserRepository userRepository, BaseLocationRepository baseRepository,
                                  EntityManager entityManager, TransactionTemplate transactionTemplate,
                                  @Value("${application.simulation.fleet.address-pool-size}") int addressPoolSize,
                                  @Value("${application.simulation.fleet.weekday-orders-min}") int weekdayOrdersMin,
                                  @Value("${application.simulation.fleet.weekday-orders-max}") int weekdayOrdersMax,
                                  @Value("${application.simulation.fleet.saturday-orders-min}") int saturdayOrdersMin,
                                  @Value("${application.simulation.fleet.saturday-orders-max}") int saturdayOrdersMax,
                                  @Value("${application.simulation.fleet.orders-from-hour}") int ordersFromHour,
                                  @Value("${application.simulation.fleet.orders-to-hour}") int ordersToHour,
                                  @Value("${application.simulation.fleet.shift-start-hour}") int shiftStartHour,
                                  @Value("${application.simulation.fleet.shift-min-hours}") double shiftMinHours,
                                  @Value("${application.simulation.fleet.shift-max-hours}") double shiftMaxHours,
                                  @Value("${application.simulation.fleet.threads}") int threads,
                                  @Value("${application.simulation.fleet.destination-stop-minutes}") int destinationStopMinutes,
                                  @Value("${application.simulation.fleet.photo-days}") int photoDays,
                                  @Value("${application.simulation.fleet.route-event-days}") int routeEventDays) {
        this.planningService = planningService;
        this.trackingService = trackingService;
        this.settlementService = settlementService;
        this.batteryService = batteryService;
        this.weatherService = weatherService;
        this.addressPool = addressPool;
        this.photoGenerator = photoGenerator;
        this.eventRecorder = eventRecorder;
        this.photoRepository = photoRepository;
        this.routeRepository = routeRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.baseRepository = baseRepository;
        this.entityManager = entityManager;
        this.transactionTemplate = transactionTemplate;
        this.settings = new Settings(addressPoolSize, weekdayOrdersMin, weekdayOrdersMax, saturdayOrdersMin, saturdayOrdersMax,
                ordersFromHour, ordersToHour, shiftStartHour, shiftMinHours, shiftMaxHours, threads, destinationStopMinutes,
                photoDays, routeEventDays);
    }

    /**
     * Zwraca stan symulacji.
     *
     * @return stan symulacji
     */
    public SimulationStatus getStatus() {
        return status;
    }

    /**
     * Zwraca parametry scenariusza.
     *
     * @return parametry scenariusza
     */
    public Settings getSettings() {
        return settings;
    }

    /**
     * Uruchamia symulację w tle dla ostatnich dni (do wczoraj).
     *
     * @param days liczba dni
     * @return false, jeśli symulacja już trwa
     */
    public boolean start(int days) {
        if (!running.compareAndSet(false, true)) {
            return false;
        }
        LocalDate to = LocalDate.now().minusDays(1);
        LocalDate from = to.minusDays(days - 1L);
        status = new SimulationStatus(true, "Start", 0, days, from, to, 0, 0, 0, 0, LocalDateTime.now(), null, null);
        Thread thread = new Thread(() -> run(from, to), "fleet-simulation");
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    /**
     * Przeprowadza całą symulację: adresy, pogoda, czyszczenie danych, przebieg dni, zapis aut.
     *
     * @param from pierwszy dzień
     * @param to ostatni dzień
     */
    private void run(LocalDate from, LocalDate to) {
        Counters counters = new Counters();
        try {
            // Pula adresów docelowych
            List<SimulationAddress> addresses = addressPool.ensurePool(settings.addressPoolSize(),
                    count -> update("Pobieranie adresów (" + count + "/" + settings.addressPoolSize() + ")",
                            count * 30 / Math.max(1, settings.addressPoolSize()), counters));
            if (addresses.isEmpty()) {
                throw new IllegalStateException("Pula adresów jest pusta");
            }
            log.info("Symulacja: {} adresów, {}", addresses.size(), SimulationAddressPool.describe(addresses));

            // Temperatury z archiwum pogody
            update("Pobieranie temperatur", 30, counters);
            List<BaseLocation> bases = baseRepository.findAll();
            BaseLocation center = bases.getFirst();
            Map<LocalDate, Double> temperatures = weatherService.getDailyTemperatures(
                    center.getLatitude(), center.getLongitude(), from, to);

            // Czyści trasy i zdarzenia, ustawia auta na start
            update("Czyszczenie danych", 31, counters);
            clearData();
            List<Vehicle> vehicles = vehicleRepository.findAll().stream()
                    .filter(vehicle -> vehicle.getVehicleType() != null)
                    .peek(FleetSimulationService::resetVehicle)
                    .toList();
            List<User> drivers = userRepository.findByRole(Role.DRIVER);
            List<LocalDate> days = from.datesUntil(to.plusDays(1)).toList();
            photosFrom = to.plusDays(1).minusDays(Math.max(0, settings.photoDays())).atStartOfDay();
            routeEventsFrom = to.plusDays(1).minusDays(Math.max(0, settings.routeEventDays())).atStartOfDay();
            unreadFrom = to.atStartOfDay();

            // Bazy liczone równolegle
            int totalBaseDays = bases.size() * days.size();
            ExecutorService executor = Executors.newFixedThreadPool(Math.max(1, settings.threads()));
            try {
                List<Future<?>> futures = new ArrayList<>();
                for (BaseLocation base : bases) {
                    List<SimVehicle> baseVehicles = vehicles.stream()
                            .filter(vehicle -> sameBase(vehicle.getCurrentBase(), base.getName()))
                            .map(SimVehicle::new).toList();
                    List<SimDriver> baseDrivers = drivers.stream()
                            .filter(driver -> base.getId().equals(driver.getBaseId()))
                            .map(SimDriver::new).toList();
                    futures.add(executor.submit(() -> simulateBase(base, baseVehicles, baseDrivers, days, temperatures,
                            addresses, counters, totalBaseDays)));
                }
                for (Future<?> future : futures) {
                    future.get();
                }
            } finally {
                executor.shutdownNow();
            }

            // Zapisuje stan aut z końca symulacji
            update("Zapisywanie stanu floty", 99, counters);
            vehicles.forEach(vehicle -> vehicle.setStatus(VehicleStatus.DOSTEPNY));
            vehicleRepository.saveAll(vehicles);

            status = new SimulationStatus(false, "Zakończona", 100, days.size(), from, to, counters.created.get(),
                    counters.finished.get(), counters.notServed.get(), counters.infeasible.get(), status.startedAt(),
                    LocalDateTime.now(), null);
            log.info("Symulacja zakończona: {} zleceń, {} tras, {} niezrealizowanych, {} niewykonalnych",
                    counters.created.get(), counters.finished.get(), counters.notServed.get(), counters.infeasible.get());
        } catch (Exception e) {
            log.error("Symulacja floty przerwana", e);
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            status = new SimulationStatus(false, "Błąd", status.progressPercent(), status.days(), from, to,
                    counters.created.get(), counters.finished.get(), counters.notServed.get(), counters.infeasible.get(),
                    status.startedAt(), LocalDateTime.now(), cause.getMessage());
        } finally {
            running.set(false);
        }
    }

    /**
     * Symuluje kolejne dni jednej bazy.
     *
     * @param base baza
     * @param vehicles auta bazy
     * @param drivers kierowcy bazy
     * @param days dni symulacji
     * @param temperatures temperatury dzienne
     * @param addresses pula adresów
     * @param counters liczniki
     * @param totalBaseDays liczba wszystkich dni baz (do postępu)
     */
    private void simulateBase(BaseLocation base, List<SimVehicle> vehicles, List<SimDriver> drivers, List<LocalDate> days,
                              Map<LocalDate, Double> temperatures, List<SimulationAddress> addresses, Counters counters,
                              int totalBaseDays) {
        Random random = new Random(base.getId() * 7919L + days.getFirst().toEpochDay());
        LocalDateTime[] chargers = new LocalDateTime[Math.max(1, base.effectiveChargerCount())];
        Arrays.fill(chargers, LocalDateTime.MIN);
        BaseRun run = new BaseRun(chargers, random, drivers.stream().map(driver -> driver.user).toList());
        List<Order> pending = new ArrayList<>();

        for (LocalDate day : days) {
            if (day.getDayOfWeek() != DayOfWeek.SUNDAY && !drivers.isEmpty() && !vehicles.isEmpty()) {
                startShifts(drivers, day, random);
                List<Order> newOrders = generateOrders(day, random, addresses);
                counters.created.addAndGet(newOrders.size());
                pending.addAll(newOrders);
                pending = dispatchDay(base, pending, vehicles, drivers, run, day,
                        temperatures.getOrDefault(day, 15.0), counters);
                // Czasem wiadomość menedżera do kierowcy
                eventRecorder.maybeSendMessage(run.drivers(), day.atTime(7, 0).plusMinutes(random.nextInt(9 * 60)),
                        unreadFrom, random);
            }
            int done = counters.baseDaysDone.incrementAndGet();
            update("Symulacja dni", 32 + (int) (67L * done / totalBaseDays), counters);
        }
        counters.notServed.addAndGet(pending.size());
    }

    /**
     * Ustala zmiany kierowców w danym dniu.
     *
     * @param drivers kierowcy bazy
     * @param day dzień
     * @param random generator losowy
     */
    private void startShifts(List<SimDriver> drivers, LocalDate day, Random random) {
        for (SimDriver driver : drivers) {
            driver.shiftStart = day.atTime(settings.shiftStartHour(), 0).plusMinutes(random.nextInt(61));
            double hours = settings.shiftMinHours() + random.nextDouble() * (settings.shiftMaxHours() - settings.shiftMinHours());
            driver.shiftEnd = driver.shiftStart.plusMinutes(Math.round(hours * 60));
            driver.workedMinutes = 0;
        }
    }

    /**
     * Losuje zlecenia dnia: liczba (mniej w sobotę), godziny, klasa auta i adres.
     *
     * @param day dzień
     * @param random generator losowy
     * @param addresses pula adresów
     * @return zlecenia dnia według godziny
     */
    private List<Order> generateOrders(LocalDate day, Random random, List<SimulationAddress> addresses) {
        boolean saturday = day.getDayOfWeek() == DayOfWeek.SATURDAY;
        int min = saturday ? settings.saturdayOrdersMin() : settings.weekdayOrdersMin();
        int max = saturday ? settings.saturdayOrdersMax() : settings.weekdayOrdersMax();
        int count = min + random.nextInt(Math.max(1, max - min + 1));
        int windowMinutes = Math.max(1, (settings.ordersToHour() - settings.ordersFromHour()) * 60);
        VehicleType[] types = VehicleType.values();

        List<Order> orders = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            LocalDateTime createdAt = day.atTime(settings.ordersFromHour(), 0).plusMinutes(random.nextInt(windowMinutes));
            orders.add(new Order(createdAt, types[random.nextInt(types.length)], addresses.get(random.nextInt(addresses.size()))));
        }
        orders.sort(Comparator.comparing(order -> order.createdAt));
        return orders;
    }

    /**
     * Realizuje zlecenia dnia w kolejności przyjęcia; zwraca zlecenia przeniesione na następny dzień.
     *
     * @param base baza
     * @param pending zlecenia oczekujące
     * @param vehicles auta bazy
     * @param drivers kierowcy bazy
     * @param run stan bazy
     * @param day dzień
     * @param temperature temperatura dnia
     * @param counters liczniki
     * @return zlecenia niezrealizowane w tym dniu
     */
    private List<Order> dispatchDay(BaseLocation base, List<Order> pending, List<SimVehicle> vehicles, List<SimDriver> drivers,
                                    BaseRun run, LocalDate day, double temperature, Counters counters) {
        List<Order> carriedOver = new ArrayList<>();
        LocalDateTime lastShiftEnd = drivers.stream().map(driver -> driver.shiftEnd).max(Comparator.naturalOrder()).orElseThrow();

        for (Order order : pending) {
            LocalDateTime earliest = order.createdAt.isAfter(day.atStartOfDay()) ? order.createdAt : day.atStartOfDay();
            Optional<Boolean> result = tryDispatch(base, order, earliest, lastShiftEnd, vehicles, drivers, run, temperature);
            if (result.isEmpty()) {
                carriedOver.add(order);
            } else if (result.get()) {
                counters.finished.incrementAndGet();
            } else {
                counters.infeasible.incrementAndGet();
            }
        }
        return carriedOver;
    }

    /**
     * Szuka najwcześniejszej chwili z wolnym autem i kierowcą, planuje i realizuje zlecenie.
     *
     * @param base baza
     * @param order zlecenie
     * @param earliest najwcześniejsza chwila startu
     * @param lastShiftEnd koniec najdłuższej zmiany w dniu
     * @param vehicles auta bazy
     * @param drivers kierowcy bazy
     * @param run stan bazy
     * @param temperature temperatura dnia
     * @return true = zrealizowane, false = niewykonalne, pusty = przenieść na następny dzień
     */
    private Optional<Boolean> tryDispatch(BaseLocation base, Order order, LocalDateTime earliest, LocalDateTime lastShiftEnd,
                                          List<SimVehicle> vehicles, List<SimDriver> drivers, BaseRun run,
                                          double temperature) {
        List<SimVehicle> ofType = vehicles.stream().filter(v -> v.vehicle.getVehicleType() == order.type).toList();
        if (ofType.isEmpty()) {
            return Optional.of(false);
        }
        // Chwile, w których zwalniają się auta tej klasy
        List<LocalDateTime> moments = new ArrayList<>(ofType.stream().map(v -> v.availableAt)
                .filter(moment -> moment.isAfter(earliest)).sorted().toList());
        moments.addFirst(earliest);

        for (LocalDateTime moment : moments) {
            LocalDateTime driverReady = drivers.stream().map(this::readyAt).min(Comparator.naturalOrder()).orElseThrow();
            LocalDateTime time = moment.isAfter(driverReady) ? moment : driverReady;
            if (time.isAfter(lastShiftEnd)) {
                return Optional.empty();
            }
            List<Vehicle> candidates = ofType.stream().filter(v -> !v.availableAt.isAfter(time)).map(v -> v.vehicle).toList();
            if (candidates.isEmpty()) {
                continue;
            }

            RoutePlanningService.RoutePlanResult plan;
            try {
                plan = planningService.planCheapestVehicle(candidates, base.getLongitude(), base.getLatitude(),
                        order.address.getLongitude(), order.address.getLatitude(), temperature);
            } catch (RouteNotFeasibleException e) {
                continue;
            }

            // Kierowca, który zdąży wrócić przed końcem zmiany (powrót ≈ czas jazdy do celu)
            double estimatedMinutes = plan.getTotalDurationMinutes() + settings.destinationStopMinutes() + plan.getDrivingMinutes();
            Optional<SimDriver> driver = drivers.stream()
                    .filter(d -> !startFor(d, time).plusMinutes(Math.round(estimatedMinutes)).isAfter(d.shiftEnd))
                    .min(Comparator.comparing((SimDriver d) -> startFor(d, time)).thenComparingDouble(d -> d.workedMinutes));
            if (driver.isEmpty()) {
                return Optional.empty();
            }
            SimVehicle vehicle = ofType.stream().filter(v -> v.vehicle.getId().equals(plan.getAssignedVehicleId())).findFirst().orElseThrow();
            return Optional.of(execute(base, order, plan, vehicle, driver.get(), startFor(driver.get(), time), run, temperature));
        }
        // Żadne auto tej klasy nie przejedzie trasy nawet po naładowaniu
        return Optional.of(false);
    }

    /**
     * Zwraca chwilę, od której kierowca może zacząć pracę.
     *
     * @param driver kierowca
     * @return chwila gotowości
     */
    private LocalDateTime readyAt(SimDriver driver) {
        return driver.freeAt.isAfter(driver.shiftStart) ? driver.freeAt : driver.shiftStart;
    }

    /**
     * Zwraca chwilę startu trasy dla kierowcy: nie wcześniej niż podana chwila i jego gotowość.
     *
     * @param driver kierowca
     * @param time najwcześniejsza chwila
     * @return chwila startu
     */
    private LocalDateTime startFor(SimDriver driver, LocalDateTime time) {
        LocalDateTime ready = readyAt(driver);
        return ready.isAfter(time) ? ready : time;
    }

    /**
     * Realizuje zlecenie: zapisuje trasę, buduje oś czasu tam i z powrotem, rozlicza i ładuje auto w bazie.
     *
     * @param base baza
     * @param order zlecenie
     * @param plan plan trasy z wybranym autem
     * @param simVehicle auto
     * @param driver kierowca
     * @param start chwila odbioru auta
     * @param run stan bazy
     * @param temperature temperatura dnia
     * @return true, jeśli trasa została zrealizowana
     */
    private boolean execute(BaseLocation base, Order order, RoutePlanningService.RoutePlanResult plan, SimVehicle simVehicle,
                            SimDriver driver, LocalDateTime start, BaseRun run, double temperature) {
        Vehicle vehicle = simVehicle.vehicle;
        RouteEntity route = new RouteEntity();
        route.setEmployeeId(String.valueOf(driver.user.getId()));
        route.setVehicleId(vehicle.getId());
        route.setVehicleRegistrationNumber(vehicle.getRegistrationNumber());
        route.setStartAddress(base.getName());
        route.setEndAddress(order.address.getLabel());
        route.setDistanceKm(plan.getDistanceKm());
        route.setEnergyRequiredKWh(plan.getEnergyRequiredKWh());
        route.setVehicleRangeKm(plan.getVehicleRangeKm());
        route.setReturnBaseName(plan.getReturnBaseName());
        route.setStartLat(base.getLatitude());
        route.setStartLng(base.getLongitude());
        route.setEndLat(order.address.getLatitude());
        route.setEndLng(order.address.getLongitude());
        route.setChargingStops(new ArrayList<>(plan.getChargingStops().stream().map(FleetSimulationService::toStop).toList()));
        route.setPlannedCost(toPlannedCost(plan.getCost()));
        route.setCreatedAt(order.createdAt);
        route.setStartedAt(start);
        route.setStatus(RouteEntity.STATUS_IN_PROGRESS);
        routeRepository.save(route);

        double pickupMileage = Optional.ofNullable(vehicle.getTotalMileage()).orElse(0.0);
        int pickupSoc = vehicle.getStateOfCharge();

        // Dojazd do celu
        trackingService.recordOutboundPath(route, vehicle, temperature, null, null);
        Optional<double[]> outbound = trackingService.outboundResult(route);
        Optional<Double> arrivedSec = segmentTime(route, Type.AT_DESTINATION, false);
        if (outbound.isEmpty() || arrivedSec.isEmpty()) {
            routeRepository.delete(route);
            return false;
        }
        batteryService.applySimulatedDrive(vehicle, outbound.get()[0], outbound.get()[1]);
        route.setArrivedAt(start.plusNanos((long) (arrivedSec.get() * 1e9)));

        // Postój u klienta, potem powrót do bazy
        double departSec = arrivedSec.get() + settings.destinationStopMinutes() * 60.0;
        trackingService.recordReturnPath(route, vehicle, temperature, departSec);
        Optional<double[]> back = trackingService.returnResult(route);
        Optional<Double> returnedSec = segmentTime(route, Type.RETURN, true);
        if (back.isEmpty() || returnedSec.isEmpty()) {
            routeRepository.delete(route);
            return false;
        }
        batteryService.applySimulatedDrive(vehicle, back.get()[0], back.get()[1]);
        LocalDateTime finishedAt = start.plusNanos((long) (returnedSec.get() * 1e9));
        route.setFinishedAt(finishedAt);
        route.setStatus(RouteEntity.STATUS_FINISHED);
        settlementService.settleFromTimeline(route);
        // Przebieg trasy nie jest potrzebny po zakończeniu
        route.setPathGeometry(null);
        routeRepository.save(route);
        if (!finishedAt.isBefore(photosFrom)) {
            savePhoto(route, RoutePhoto.TYPE_PICKUP, vehicle, start, pickupMileage, pickupSoc, base.getName());
            savePhoto(route, RoutePhoto.TYPE_DROPOFF, vehicle, finishedAt,
                    Optional.ofNullable(vehicle.getTotalMileage()).orElse(0.0), vehicle.getStateOfCharge(), base.getName());
        }

        driver.freeAt = finishedAt;
        driver.workedMinutes += Duration.between(start, finishedAt).toMinutes();
        if (plan.getReturnBaseName() != null) {
            vehicle.setCurrentBase(plan.getReturnBaseName());
        }
        eventRecorder.recordRoute(route, driver.user, !finishedAt.isBefore(routeEventsFrom), unreadFrom, run.random());
        chargeAtBase(simVehicle, finishedAt, run, base);
        return true;
    }

    /**
     * Zapisuje przykładowe zdjęcie odbioru albo zwrotu auta.
     *
     * @param route trasa
     * @param type ODBIOR albo ZWROT
     * @param vehicle auto
     * @param time chwila zdjęcia
     * @param mileageKm przebieg z licznika [km]
     * @param socPercent stan baterii [%]
     * @param place miejsce
     */
    private void savePhoto(RouteEntity route, String type, Vehicle vehicle, LocalDateTime time, double mileageKm,
                           int socPercent, String place) {
        RoutePhoto photo = new RoutePhoto();
        photo.setRouteId(route.getId());
        photo.setType(type);
        photo.setContentType("image/jpeg");
        photo.setData(photoGenerator.create(new SimulationPhotoGenerator.PhotoData(type, vehicle.getRegistrationNumber(),
                vehicle.getModel(), time, mileageKm, socPercent, place)));
        photo.setCreatedAt(time);
        photoRepository.save(photo);
    }

    /**
     * Ładuje auto w bazie do 100%, gdy wróciło z baterią poniżej progu; czeka na wolną ładowarkę.
     *
     * @param simVehicle auto
     * @param returnedAt chwila powrotu
     * @param run stan bazy
     * @param base baza
     */
    private void chargeAtBase(SimVehicle simVehicle, LocalDateTime returnedAt, BaseRun run, BaseLocation base) {
        Vehicle vehicle = simVehicle.vehicle;
        LocalDateTime[] chargers = run.chargers();
        if (vehicle.getStateOfCharge() >= BatterySimulationService.AUTO_CHARGE_THRESHOLD_PERCENT) {
            simVehicle.availableAt = returnedAt;
            return;
        }
        int slot = 0;
        for (int i = 1; i < chargers.length; i++) {
            if (chargers[i].isBefore(chargers[slot])) {
                slot = i;
            }
        }
        LocalDateTime chargeStart = chargers[slot].isAfter(returnedAt) ? chargers[slot] : returnedAt;
        double missingKWh = (100 - vehicle.getStateOfCharge()) / 100.0 * vehicle.getBatteryCapacityKWh();
        double hours = missingKWh / (base.effectiveChargerPowerKW() * BatterySimulationService.CHARGING_EFFICIENCY);
        LocalDateTime chargeEnd = chargeStart.plusSeconds(Math.round(hours * 3600));
        chargers[slot] = chargeEnd;
        if (chargeStart.isAfter(returnedAt)) {
            // Wszystkie ładowarki zajęte: kolejka i czasem zlecenie podłączenia
            eventRecorder.recordChargerQueue(vehicle, base, returnedAt, chargeStart, vehicle.getStateOfCharge(), run.drivers(),
                    unreadFrom, run.random());
        }
        vehicle.setStateOfCharge(100);
        simVehicle.availableAt = chargeEnd;
    }

    /**
     * Zwraca czas początku albo końca odcinka osi czasu trasy.
     *
     * @param route trasa
     * @param type rodzaj odcinka
     * @param end true = koniec odcinka, false = początek
     * @return czas od startu trasy [s] albo pusty wynik
     */
    private Optional<Double> segmentTime(RouteEntity route, Type type, boolean end) {
        return trackingService.getTimeline(route).flatMap(timeline -> timeline.segments().stream()
                .filter(segment -> segment.type() == type)
                .findFirst()
                .map(segment -> end ? segment.endSec() : Double.valueOf(segment.startSec())));
    }

    /**
     * Zamienia postój z planu na postój zapisywany w trasie.
     *
     * @param stop postój z planu
     * @return postój trasy
     */
    private static RouteChargingStop toStop(RoutePlanningService.ChargingStop stop) {
        RouteChargingStop result = new RouteChargingStop();
        result.setName(stop.name());
        result.setLatitude(stop.latitude());
        result.setLongitude(stop.longitude());
        result.setChargeKWh(stop.chargeKWh());
        result.setChargingMinutes(stop.chargingMinutes());
        result.setChargingPowerKW(stop.chargingPowerKW());
        result.setArrivalSocPercent(stop.arrivalSocPercent());
        result.setTargetSocPercent(stop.targetSocPercent());
        result.setPricePerKWh(stop.pricePerKWh());
        result.setCostPln(stop.costPln());
        return result;
    }

    /**
     * Zamienia koszt z planu na koszt planowany zapisywany w trasie.
     *
     * @param cost koszt z planu
     * @return koszt planowany
     */
    private static PlannedRouteCost toPlannedCost(RoutePlanningService.RouteCost cost) {
        PlannedRouteCost result = new PlannedRouteCost();
        result.setTotalPln(cost.totalPln());
        result.setDepotEnergyCostPln(cost.depotEnergyCostPln());
        result.setPublicChargingCostPln(cost.publicChargingCostPln());
        result.setTimeCostPln(cost.timeCostPln());
        result.setLowSocPenaltyPln(cost.lowSocPenaltyPln());
        result.setDepotKWh(cost.depotKWh());
        result.setPublicKWh(cost.publicKWh());
        result.setFinalSocPercent(cost.finalSocPercent());
        return result;
    }

    /**
     * Usuwa trasy, zdjęcia, zgłoszenia, powiadomienia i zadania ładowania.
     */
    private void clearData() {
        transactionTemplate.executeWithoutResult(tx -> {
            for (String table : List.of("route_photos", "route_charging_stops", "assigned_routes", "driver_notifications",
                    "reports", "charging_tasks")) {
                entityManager.createNativeQuery("DELETE FROM " + table).executeUpdate();
            }
        });
    }

    /**
     * Ustawia auto na start symulacji: naładowane, dostępne, bez ładowania.
     *
     * @param vehicle auto
     */
    private static void resetVehicle(Vehicle vehicle) {
        vehicle.setStateOfCharge(100);
        vehicle.setStatus(VehicleStatus.DOSTEPNY);
        vehicle.setChargingStartSoc(null);
        vehicle.setChargingStartedAt(null);
        vehicle.setChargingEndsAt(null);
        vehicle.setChargingQueuedAt(null);
    }

    /**
     * Sprawdza, czy nazwy wskazują tę samą bazę (z przedrostkiem „Baza” albo bez).
     *
     * @param first pierwsza nazwa
     * @param second druga nazwa
     * @return true, jeśli to ta sama baza
     */
    private static boolean sameBase(String first, String second) {
        return normalize(first).equals(normalize(second));
    }

    /**
     * Ujednolica nazwę bazy.
     *
     * @param name nazwa bazy
     * @return nazwa bez przedrostka, małymi literami
     */
    private static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String lower = name.trim().toLowerCase(Locale.forLanguageTag("pl"));
        return lower.startsWith("baza ") ? lower.substring(5).trim() : lower;
    }

    /**
     * Aktualizuje stan symulacji.
     *
     * @param phase etap
     * @param progress postęp [%]
     * @param counters liczniki
     */
    private synchronized void update(String phase, int progress, Counters counters) {
        SimulationStatus current = status;
        status = new SimulationStatus(true, phase, Math.max(current.progressPercent(), Math.min(99, progress)), current.days(),
                current.from(), current.to(), counters.created.get(), counters.finished.get(), counters.notServed.get(),
                counters.infeasible.get(), current.startedAt(), null, null);
    }
}
