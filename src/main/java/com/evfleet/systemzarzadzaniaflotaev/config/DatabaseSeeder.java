package com.evfleet.systemzarzadzaniaflotaev.config;

import com.evfleet.systemzarzadzaniaflotaev.model.BaseLocation;
import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import com.evfleet.systemzarzadzaniaflotaev.model.DriverNotification;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import com.evfleet.systemzarzadzaniaflotaev.model.StationStatus;
import com.evfleet.systemzarzadzaniaflotaev.repository.BaseLocationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingStationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.DriverNotificationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ReportRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Wypełnia bazę danymi startowymi. */
@Component
@RequiredArgsConstructor
public class DatabaseSeeder implements CommandLineRunner {

    /** Hasło kont testowych. */
    private static final String TEST_PASSWORD = "0000";

    /** Repozytorium pojazdów. */
    private final VehicleRepository vehicleRepository;
    /** Repozytorium baz. */
    private final BaseLocationRepository baseLocationRepository;
    /** Repozytorium użytkowników. */
    private final UserRepository userRepository;
    /** Koder haseł. */
    private final PasswordEncoder passwordEncoder;
    /** Repozytorium zgłoszeń. */
    private final ReportRepository reportRepository;
    /** Repozytorium stacji. */
    private final ChargingStationRepository chargingStationRepository;
    /** Repozytorium tras. */
    private final RouteEntityRepository routeEntityRepository;
    /** Repozytorium powiadomień kierowców. */
    private final DriverNotificationRepository driverNotificationRepository;

    /**
     * Uzupełnia puste tabele danymi startowymi i dodaje brakujące pojazdy.
     *
     * @param args argumenty startowe
     */
    @Override
    public void run(String... args) throws Exception {
        if (baseLocationRepository.count() == 0) {
            seedBases();
            System.out.println("✅ Pomyślnie załadowano 10 baz firmowych na Śląsku!");
        }

        if (chargingStationRepository.count() == 0) {
            seedChargingStations();
            System.out.println("✅ Pomyślnie załadowano testowe stacje ładowania!");
        }

        // Dodaje brakujące pojazdy floty
        seedVehicles();

        // Tworzy menedżera przed kierowcami
        if (userRepository.findByRole(Role.MANAGER).isEmpty()) {
            User manager = seedManager();
            System.out.println("✅ Utworzono konto menedżera testowego, ID: " + manager.getId() + ", hasło: " + TEST_PASSWORD);
        }

        if (userRepository.findByRole(Role.DRIVER).isEmpty()) {
            seedDrivers();
            System.out.println("✅ Pomyślnie wygenerowano 20 kont kierowców przypisanych do baz na Śląsku!");
        }

        if (routeEntityRepository.count() == 0) {
            seedRoutes();
        }

        if (reportRepository.count() == 0) {
            seedReports();
        }
    }

    /** Dodaje testowe stacje ładowania. */
    private void seedChargingStations() {
        Object[][] stationData = {
                {"Stacja testowa Katowice Centrum", 50.2599, 19.0216, 150.0, true},
                {"Stacja testowa Katowice Giszowiec", 50.2146, 19.0729, 50.0, true},
                {"Stacja testowa Gliwice Centrum", 50.2976, 18.6766, 50.0, true},
                {"Stacja testowa Zabrze DK88", 50.3005, 18.7930, 100.0, true},
                {"Stacja testowa Bytom Centrum", 50.3480, 18.9157, 22.0, true},
                {"Stacja testowa Sosnowiec Centrum", 50.2787, 19.1270, 50.0, true},
                {"Stacja testowa Tychy Centrum", 50.1245, 18.9836, 50.0, true},
                {"Stacja testowa Rybnik Centrum", 50.0955, 18.5419, 100.0, true},
                {"Stacja testowa Dąbrowa Górnicza", 50.3249, 19.1875, 22.0, true},
                {"Stacja testowa Chorzów Centrum", 50.2966, 18.9545, 50.0, false},
                {"Stacja testowa Ruda Śląska", 50.2585, 18.8560, 150.0, true},
                {"Stacja testowa Częstochowa", 50.8118, 19.1203, 150.0, true},
                {"Stacja testowa Myszków", 50.5748, 19.3225, 50.0, true},
                {"Stacja testowa Zawiercie", 50.4877, 19.4170, 50.0, true},
                {"Stacja testowa Tarnowskie Góry", 50.4455, 18.8615, 100.0, true},
                {"Stacja testowa Lubliniec", 50.6683, 18.6840, 50.0, true},
                {"Stacja testowa Pszczyna", 49.9783, 18.9445, 100.0, true},
                {"Stacja testowa Bielsko-Biała", 49.8224, 19.0444, 150.0, true},
                {"Stacja testowa Żywiec", 49.6892, 19.2060, 50.0, true},
                {"Stacja testowa Cieszyn", 49.7497, 18.6325, 50.0, true},
                {"Stacja testowa Jastrzębie-Zdrój", 49.9506, 18.5915, 22.0, true},
                {"Stacja testowa Wodzisław Śląski", 50.0037, 18.4614, 50.0, true},
                {"Stacja testowa Racibórz", 50.0919, 18.2192, 100.0, true}
        };

        GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        List<ChargingStation> stations = new ArrayList<>();
        for (Object[] data : stationData) {
            ChargingStation station = new ChargingStation();
            station.setName((String) data[0]);
            station.setPowerKW((Double) data[3]);
            station.applyStatus((Boolean) data[4] ? StationStatus.WOLNA : StationStatus.NIEDOSTEPNA, null, null, null);
            station.setLocation(geometryFactory.createPoint(new Coordinate((Double) data[2], (Double) data[1])));
            stations.add(station);
        }
        chargingStationRepository.saveAll(stations);
    }

    /**
     * Tworzy konto menedżera testowego.
     *
     * @return menedżer testowy
     */
    private User seedManager() {
        return userRepository.save(User.builder()
                .firstName("Menedżer")
                .lastName("Testowy")
                .email("manager@evfleet.com")
                .password(passwordEncoder.encode(TEST_PASSWORD))
                .role(Role.MANAGER)
                .build());
    }

    /** Dodaje przykładowe trasy: dwie zakończone i jedną zleconą. */
    private void seedRoutes() {
        Optional<User> historyDriver = userRepository.findByEmail("kierowca1@evfleet.com");
        Optional<Vehicle> historyVehicle = findVehicle("SK 2000VAN");
        if (historyDriver.isPresent() && historyVehicle.isPresent()) {
            routeEntityRepository.save(sampleRoute(historyDriver.get(), historyVehicle.get(), "Katowice", RouteEntity.STATUS_FINISHED,
                    "Baza Katowice", 50.2649, 19.0238, "Gliwice, Rynek", 50.2945, 18.6714, 27.9, LocalDateTime.now().minusDays(2), 31));
            routeEntityRepository.save(sampleRoute(historyDriver.get(), historyVehicle.get(), "Katowice", RouteEntity.STATUS_FINISHED,
                    "Baza Katowice", 50.2649, 19.0238, "Tychy, Rynek", 50.1245, 18.9836, 19.4, LocalDateTime.now().minusDays(1), 24));
        }

        Optional<User> assignedDriver = userRepository.findByEmail("kierowca13@evfleet.com");
        Optional<Vehicle> assignedVehicle = findVehicle("SR 2600VAN");
        if (assignedDriver.isPresent() && assignedVehicle.isPresent()
                && assignedVehicle.get().getStatus() == VehicleStatus.DOSTEPNY) {
            RouteEntity route = routeEntityRepository.save(sampleRoute(assignedDriver.get(), assignedVehicle.get(), "Rybnik", RouteEntity.STATUS_ASSIGNED,
                    "Baza Rybnik", 50.0971, 18.5413, "Wodzisław Śląski, Rynek", 50.0037, 18.4614, 17.6, null, 0));

            assignedVehicle.get().setStatus(VehicleStatus.W_TRASIE);
            vehicleRepository.save(assignedVehicle.get());

            DriverNotification notification = new DriverNotification();
            notification.setEmployeeId(route.getEmployeeId());
            notification.setRouteId(route.getId());
            notification.setVehicleRegistration(route.getVehicleRegistrationNumber());
            notification.setDescription("Zlecono Ci nową trasę: " + route.getStartAddress() + " → " + route.getEndAddress());
            driverNotificationRepository.save(notification);
        }
    }

    /**
     * Tworzy przykładową trasę.
     *
     * @param driver kierowca
     * @param vehicle pojazd
     * @param returnBase baza powrotu
     * @param status status trasy
     * @param startAddress adres startowy
     * @param startLat szerokość geograficzna startu
     * @param startLng długość geograficzna startu
     * @param endAddress adres docelowy
     * @param endLat szerokość geograficzna celu
     * @param endLng długość geograficzna celu
     * @param distanceKm dystans w km
     * @param startedAt czas odbioru pojazdu
     * @param drivingMinutes czas jazdy w minutach
     * @return przykładowa trasa
     */
    private RouteEntity sampleRoute(User driver, Vehicle vehicle, String returnBase, String status,
                                    String startAddress, double startLat, double startLng,
                                    String endAddress, double endLat, double endLng,
                                    double distanceKm, LocalDateTime startedAt, int drivingMinutes) {
        RouteEntity route = new RouteEntity();
        route.setEmployeeId(String.valueOf(driver.getId()));
        route.setVehicleId(vehicle.getId());
        route.setVehicleRegistrationNumber(vehicle.getRegistrationNumber());
        route.setStartAddress(startAddress);
        route.setStartLat(startLat);
        route.setStartLng(startLng);
        route.setEndAddress(endAddress);
        route.setEndLat(endLat);
        route.setEndLng(endLng);
        route.setDistanceKm(distanceKm);
        route.setEnergyRequiredKWh(distanceKm * 0.22);
        route.setVehicleRangeKm(150.0);
        route.setReturnBaseName(returnBase);
        route.setStatus(status);
        if (startedAt != null) {
            route.setStartedAt(startedAt);
            route.setArrivedAt(startedAt.plusMinutes(drivingMinutes));
        }
        return route;
    }

    /**
     * Zwraca pojazd po numerze rejestracyjnym.
     *
     * @param registrationNumber numer rejestracyjny
     * @return pojazd albo pusty wynik
     */
    private Optional<Vehicle> findVehicle(String registrationNumber) {
        return vehicleRepository.findAll().stream()
                .filter(vehicle -> registrationNumber.equals(vehicle.getRegistrationNumber()))
                .findFirst();
    }

    /** Dodaje przykładowe zgłoszenie. */
    private void seedReports() {
        userRepository.findByEmail("kierowca1@evfleet.com").ifPresent(driver -> reportRepository.save(Report.builder()
                .description("Kontrolka ciśnienia w oponach świeci się po dłuższej jeździe.")
                .type(Report.TYPE_ISSUE)
                .employeeId(String.valueOf(driver.getId()))
                .vehicleRegistration("SK 2000VAN")
                .createdAt(LocalDateTime.now().minusDays(1))
                .build()));
    }

    /** Dodaje bazy floty z ładowarkami. */
    private void seedBases() {
        Object[][] baseData = {
                {"Baza Katowice", 50.2649, 19.0238},
                {"Baza Gliwice", 50.2945, 18.6714},
                {"Baza Zabrze", 50.3259, 18.7857},
                {"Baza Bytom", 50.3473, 18.9186},
                {"Baza Sosnowiec", 50.2865, 19.1042},
                {"Baza Tychy", 50.0123, 18.9856},
                {"Baza Rybnik", 50.0971, 18.5413},
                {"Baza Dąbrowa Górnicza", 50.3205, 19.1834},
                {"Baza Chorzów", 50.2975, 18.9513},
                {"Baza Ruda Śląska", 50.2923, 18.8517}
        };

        List<BaseLocation> bases = new ArrayList<>();
        for (Object[] data : baseData) {
            BaseLocation base = new BaseLocation();
            base.setName((String) data[0]);
            base.setLatitude((Double) data[1]);
            base.setLongitude((Double) data[2]);
            base.setChargerCount(BaseLocation.DEFAULT_CHARGER_COUNT);
            base.setChargerPowerKW(BaseLocation.DEFAULT_CHARGER_POWER_KW);
            bases.add(base);
        }

        baseLocationRepository.saveAll(bases);
    }

    /**
     * Parametry modelu pojazdu.
     *
     * @param model nazwa modelu
     * @param batteryKWh pojemność baterii w kWh
     * @param maxChargingPowerKW maksymalna moc ładowania w kW
     * @param consumptionKWhPerKm zużycie w kWh/km
     */
    private record VehicleSpec(String model, double batteryKWh, double maxChargingPowerKW, double consumptionKWhPerKm) {
    }

    /** Modele osobowe. */
    private static final VehicleSpec[] LUXURY_CARS = {
            new VehicleSpec("Tesla Model S Plaid", 100.0, 250.0, 0.19),
            new VehicleSpec("Mercedes EQS 450+", 108.4, 200.0, 0.18),
            new VehicleSpec("Porsche Taycan 4S", 93.4, 270.0, 0.21),
            new VehicleSpec("Audi RS e-tron GT", 93.4, 270.0, 0.22),
            new VehicleSpec("BMW i7 xDrive60", 101.7, 195.0, 0.20),
            new VehicleSpec("Lucid Air Grand Touring", 112.0, 300.0, 0.16),
            new VehicleSpec("Tesla Model X", 100.0, 250.0, 0.21),
            new VehicleSpec("Mercedes EQE 350", 90.6, 170.0, 0.18),
            new VehicleSpec("Porsche Taycan Turbo", 93.4, 270.0, 0.22),
            new VehicleSpec("BMW iX xDrive50", 105.2, 195.0, 0.21)
    };

    /** Modele małych dostawczych. */
    private static final VehicleSpec[] SMALL_VANS = {
            new VehicleSpec("Renault Kangoo Van E-Tech", 45.0, 80.0, 0.20),
            new VehicleSpec("Nissan Townstar EV", 44.0, 75.0, 0.20),
            new VehicleSpec("Peugeot e-Partner", 50.0, 100.0, 0.21),
            new VehicleSpec("Citroen e-Berlingo Van", 50.0, 100.0, 0.21),
            new VehicleSpec("Opel Combo-e Cargo", 50.0, 100.0, 0.21),
            new VehicleSpec("Toyota Proace City Electric", 50.0, 100.0, 0.21),
            new VehicleSpec("Fiat E-Doblo", 50.0, 100.0, 0.21),
            new VehicleSpec("Renault Kangoo Maxi Z.E.", 33.0, 22.0, 0.19),
            new VehicleSpec("Nissan e-NV200", 40.0, 50.0, 0.22),
            new VehicleSpec("Maxus eDeliver 3", 50.2, 45.0, 0.23)
    };

    /** Modele dużych dostawczych. */
    private static final VehicleSpec[] LARGE_VANS = {
            new VehicleSpec("Ford E-Transit", 68.0, 115.0, 0.30),
            new VehicleSpec("Mercedes eSprinter", 113.0, 115.0, 0.31),
            new VehicleSpec("Fiat E-Ducato", 79.0, 50.0, 0.29),
            new VehicleSpec("Renault Master E-Tech", 52.0, 130.0, 0.28),
            new VehicleSpec("Volkswagen e-Crafter", 35.8, 40.0, 0.27),
            new VehicleSpec("Maxus eDeliver 9", 88.5, 80.0, 0.31),
            new VehicleSpec("Peugeot e-Boxer", 70.0, 100.0, 0.30),
            new VehicleSpec("Citroen e-Jumper", 70.0, 100.0, 0.30),
            new VehicleSpec("Opel Movano-e", 70.0, 100.0, 0.30),
            new VehicleSpec("Iveco eDaily", 111.0, 80.0, 0.33)
    };

    /** Liczba pojazdów każdego typu w bazie. */
    private static final int VEHICLES_PER_TYPE_PER_BASE = 2;

    /** Dodaje po 2 pojazdy każdego typu w każdej bazie i uzupełnia puste parametry. */
    private void seedVehicles() {
        String[] bases = {
                "Katowice", "Gliwice", "Zabrze", "Bytom",
                "Sosnowiec", "Tychy", "Rybnik", "Dąbrowa Górnicza",
                "Chorzów", "Ruda Śląska"
        };

        String[] plates = {"SK", "SG", "SZ", "SY", "SO", "ST", "SR", "SD", "SH", "SL"};

        int created = 0;
        int completed = 0;
        for (int i = 0; i < bases.length; i++) {
            for (int slot = 0; slot < VEHICLES_PER_TYPE_PER_BASE; slot++) {
                // Drugi pojazd danego typu to inny model
                int modelIndex = (i + slot * 5) % 10;
                // Numer pojazdu w bazie
                String number = i + "0" + slot;

                int[] result = {
                        ensureVehicle(plates[i] + " 1" + number + "VIP", LUXURY_CARS[modelIndex], bases[i],
                                1500.0 + i * 200 + slot * 8000, VehicleType.OSOBOWY),
                        ensureVehicle(plates[i] + " 2" + number + "VAN", SMALL_VANS[modelIndex], bases[i],
                                12500.0 + i * 1500 + slot * 9000, VehicleType.MALY_DOSTAWCZAK),
                        ensureVehicle(plates[i] + " 3" + number + "TRK", LARGE_VANS[modelIndex], bases[i],
                                25000.0 + i * 3000 + slot * 11000, VehicleType.DUZY_DOSTAWCZAK)
                };
                for (int outcome : result) {
                    if (outcome == CREATED) created++;
                    if (outcome == COMPLETED) completed++;
                }
            }
        }

        if (created > 0 || completed > 0) {
            System.out.println("✅ Flota: dodano " + created + " pojazdów, uzupełniono parametry " + completed + " pojazdów");
        }
    }

    /** Wynik sprawdzenia pojazdu. */
    private static final int UNCHANGED = 0;
    /** Wynik: pojazd dodany. */
    private static final int CREATED = 1;
    /** Wynik: uzupełniono dane pojazdu. */
    private static final int COMPLETED = 2;

    /**
     * Tworzy brakujący pojazd albo uzupełnia jego puste parametry.
     *
     * @param registration numer rejestracyjny
     * @param spec dane modelu
     * @param base nazwa bazy
     * @param mileage przebieg w km
     * @param type typ pojazdu
     * @return CREATED, COMPLETED albo UNCHANGED
     */
    private int ensureVehicle(String registration, VehicleSpec spec, String base, double mileage, VehicleType type) {
        Optional<Vehicle> existing = vehicleRepository.findByRegistrationNumber(registration);
        if (existing.isEmpty()) {
            vehicleRepository.save(createVehicle(registration, spec, base, mileage, type));
            return CREATED;
        }

        // Uzupełnia tylko puste pola pojazdu tego samego modelu
        Vehicle vehicle = existing.get();
        if (!spec.model().equals(vehicle.getModel())) {
            return UNCHANGED;
        }
        boolean changed = false;
        if (vehicle.getMaxChargingPowerKW() == null) {
            vehicle.setMaxChargingPowerKW(spec.maxChargingPowerKW());
            changed = true;
        }
        if (vehicle.getConsumptionKWhPerKm() == null) {
            vehicle.setConsumptionKWhPerKm(spec.consumptionKWhPerKm());
            changed = true;
        }
        if (changed) {
            vehicleRepository.save(vehicle);
            return COMPLETED;
        }
        return UNCHANGED;
    }

    /**
     * Tworzy pojazd z parametrami modelu.
     *
     * @param registration numer rejestracyjny
     * @param spec dane modelu
     * @param base nazwa bazy
     * @param mileage przebieg w km
     * @param type typ pojazdu
     * @return nowy pojazd
     */
    private Vehicle createVehicle(String registration, VehicleSpec spec, String base, double mileage, VehicleType type) {
        Vehicle v = new Vehicle();
        v.setRegistrationNumber(registration);
        v.setModel(spec.model());
        v.setBatteryCapacityKWh(spec.batteryKWh());
        v.setMaxChargingPowerKW(spec.maxChargingPowerKW());
        v.setConsumptionKWhPerKm(spec.consumptionKWhPerKm());
        v.setStateOfCharge(75 + (int)(Math.random() * 26));
        v.setStatus(VehicleStatus.DOSTEPNY);
        v.setIsBlocked(false);
        v.setTotalMileage(mileage);
        v.setCurrentBase(base);
        v.setVehicleType(type);
        return v;
    }

    /** Tworzy po 2 kierowców w każdej bazie. */
    private void seedDrivers() {
        String[] bases = {
                "Katowice", "Gliwice", "Zabrze", "Bytom",
                "Sosnowiec", "Tychy", "Rybnik", "Dąbrowa Górnicza",
                "Chorzów", "Ruda Śląska"
        };

        Map<String, Long> baseIds = baseLocationRepository.findAll().stream()
                .collect(Collectors.toMap(BaseLocation::getName, BaseLocation::getId));

        List<User> drivers = new ArrayList<>();
        String encodedPassword = passwordEncoder.encode(TEST_PASSWORD);

        int driverCounter = 1;
        for (int i = 0; i < bases.length; i++) {
            String baseName = bases[i];
            Long baseId = baseIds.get("Baza " + baseName);

            for (int j = 1; j <= 2; j++) {
                String email = "kierowca" + driverCounter + "@evfleet.com";

                if (userRepository.findByEmail(email).isEmpty()) {
                    User driver = User.builder()
                            .firstName("Kierowca" + driverCounter)
                            .lastName(baseName)
                            .email(email)
                            .password(encodedPassword)
                            .role(Role.DRIVER)
                            .baseId(baseId)
                            .lastRoute("Brak aktywnej trasy")
                            .build();

                    drivers.add(driver);
                }
                driverCounter++;
            }
        }

        userRepository.saveAll(drivers);
    }
}