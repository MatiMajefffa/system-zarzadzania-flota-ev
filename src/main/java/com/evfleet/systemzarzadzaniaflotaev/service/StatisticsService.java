package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.SettledRouteRow;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import com.evfleet.systemzarzadzaniaflotaev.repository.BaseLocationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingStationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Liczy statystyki firmy, kierowców, pojazdów i klas pojazdów za wybrany okres. */
@Service
@RequiredArgsConstructor
public class StatisticsService {

    private final RouteEntityRepository routeRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final BaseLocationRepository baseRepository;
    private final ChargingStationRepository stationRepository;
    private final RouteCostModel costModel;

    /**
     * Sumy wskaźników dla grupy tras.
     *
     * @param orders liczba zakończonych zleceń
     * @param distanceKm przejechany dystans [km]
     * @param orderKm dystans zleceń do celu [km]
     * @param energyKWh zużyta energia [kWh]
     * @param publicKWh energia ze stacji publicznych [kWh]
     * @param depotKWh energia z bazy [kWh]
     * @param depotCostPln koszt energii z bazy [zł]
     * @param publicCostPln koszt ładowania publicznego [zł]
     * @param driverCostPln koszt pracy kierowców [zł]
     * @param totalCostPln koszt całkowity [zł]
     * @param workHours czas pracy [h]
     * @param drivingHours czas jazdy [h]
     * @param chargingHours czas ładowania i oczekiwania [h]
     * @param chargingStops liczba postojów na ładowanie
     * @param costPerKm koszt na km [zł]
     * @param costPerOrder koszt na zlecenie [zł]
     * @param energyCostPerKm koszt energii na km [zł]
     * @param kWhPer100Km zużycie energii [kWh/100 km]
     * @param avgEnergyPrice średnia cena energii [zł/kWh]
     */
    public record Totals(int orders, double distanceKm, double orderKm, double energyKWh, double publicKWh, double depotKWh,
                         double depotCostPln, double publicCostPln, double driverCostPln, double totalCostPln,
                         double workHours, double drivingHours,
                         double chargingHours, int chargingStops, Double costPerKm, Double costPerOrder,
                         Double energyCostPerKm, Double kWhPer100Km, Double avgEnergyPrice) {
    }

    /**
     * Podsumowanie pracy firmy.
     *
     * @param totals sumy wskaźników
     * @param previous sumy za poprzedni okres tej samej długości
     * @param ordersCreated zlecenia utworzone w okresie
     * @param ordersByStatus zlecenia utworzone w okresie według statusu
     * @param vehiclesTotal liczba pojazdów
     * @param vehiclesUsed pojazdy z co najmniej jednym zleceniem
     * @param driversTotal liczba kierowców
     * @param driversActive kierowcy z co najmniej jednym zleceniem
     */
    public record Summary(Totals totals, Totals previous, long ordersCreated, Map<String, Long> ordersByStatus,
                          int vehiclesTotal, int vehiclesUsed, int driversTotal, int driversActive) {
    }

    /**
     * Statystyki kierowcy.
     *
     * @param employeeId ID kierowcy
     * @param name imię i nazwisko
     * @param baseName baza
     * @param totals sumy wskaźników
     * @param avgOrderHours średni czas zlecenia [h]
     */
    public record DriverStats(String employeeId, String name, String baseName, Totals totals, Double avgOrderHours) {
    }

    /**
     * Statystyki pojazdu.
     *
     * @param vehicleId ID pojazdu
     * @param registrationNumber numer rejestracyjny
     * @param model model
     * @param vehicleType typ pojazdu
     * @param baseName baza
     * @param totalMileageKm przebieg całkowity [km]
     * @param totals sumy wskaźników
     */
    public record VehicleStats(Long vehicleId, String registrationNumber, String model, VehicleType vehicleType,
                               String baseName, double totalMileageKm, Totals totals) {
    }

    /**
     * Statystyki klasy pojazdów.
     *
     * @param vehicleType typ pojazdu
     * @param displayName nazwa typu
     * @param vehicleCount liczba pojazdów
     * @param totals sumy wskaźników
     */
    public record TypeStats(VehicleType vehicleType, String displayName, int vehicleCount, Totals totals) {
    }

    /**
     * Wskaźniki w jednym przedziale czasu.
     *
     * @param label etykieta przedziału
     * @param start pierwszy dzień przedziału
     * @param orders liczba zleceń
     * @param distanceKm dystans [km]
     * @param energyCostPln koszt energii [zł]
     * @param driverCostPln koszt kierowców [zł]
     * @param totalCostPln koszt całkowity [zł]
     */
    public record PeriodPoint(String label, LocalDate start, int orders, double distanceKm, double energyCostPln,
                              double driverCostPln, double totalCostPln) {
    }

    /**
     * Ceny energii.
     *
     * @param depotPrice cena w bazie [zł/kWh]
     * @param defaultPublicPrice domyślna cena publiczna [zł/kWh]
     * @param avgPublicPricePaid średnia zapłacona cena publiczna [zł/kWh]
     * @param avgPricePaid średnia cena całej energii [zł/kWh]
     * @param stationsWithPrice liczba stacji z ceną
     * @param stationMinPrice najniższa cena stacji [zł/kWh]
     * @param stationMedianPrice mediana cen stacji [zł/kWh]
     * @param stationMaxPrice najwyższa cena stacji [zł/kWh]
     * @param driverCostPerHour koszt godziny pracy kierowcy [zł]
     */
    public record EnergyPrices(double depotPrice, double defaultPublicPrice, Double avgPublicPricePaid, Double avgPricePaid,
                               int stationsWithPrice, Double stationMinPrice, Double stationMedianPrice,
                               Double stationMaxPrice, double driverCostPerHour) {
    }

    /**
     * Pełny raport statystyk.
     *
     * @param from pierwszy dzień okresu
     * @param to ostatni dzień okresu
     * @param granularity podział wykresu: DAY, WEEK albo MONTH
     * @param summary podsumowanie firmy
     * @param drivers statystyki kierowców
     * @param vehicles statystyki pojazdów
     * @param vehicleTypes statystyki klas pojazdów
     * @param timeline wskaźniki w czasie
     * @param prices ceny energii
     */
    public record StatisticsReport(LocalDate from, LocalDate to, String granularity, Summary summary,
                                   List<DriverStats> drivers, List<VehicleStats> vehicles, List<TypeStats> vehicleTypes,
                                   List<PeriodPoint> timeline, EnergyPrices prices) {
    }

    /**
     * Liczy raport statystyk za okres.
     *
     * @param from pierwszy dzień okresu
     * @param to ostatni dzień okresu (włącznie)
     * @return raport statystyk
     */
    @Transactional(readOnly = true)
    public StatisticsReport getReport(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;

        List<SettledRouteRow> rows = routeRepository.findSettledBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        List<SettledRouteRow> previousRows = routeRepository.findSettledBetween(
                from.minusDays(days).atStartOfDay(), from.atStartOfDay());

        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<User> drivers = userRepository.findByRole(Role.DRIVER);
        Map<Long, String> baseNames = new HashMap<>();
        baseRepository.findAll().forEach(base -> baseNames.put(base.getId(), base.getName()));
        Map<Long, Vehicle> vehicleById = new HashMap<>();
        vehicles.forEach(vehicle -> vehicleById.put(vehicle.getId(), vehicle));

        // Kierowcy
        Map<String, List<SettledRouteRow>> byDriver = groupBy(rows, SettledRouteRow::employeeId);
        List<DriverStats> driverStats = drivers.stream()
                .map(driver -> {
                    List<SettledRouteRow> own = byDriver.getOrDefault(String.valueOf(driver.getId()), List.of());
                    Totals totals = totals(own);
                    return new DriverStats(String.valueOf(driver.getId()), driver.getFirstName() + " " + driver.getLastName(),
                            baseNames.get(driver.getBaseId()), totals,
                            totals.orders() > 0 ? round(totals.workHours() / totals.orders()) : null);
                })
                .sorted(Comparator.comparingDouble((DriverStats stats) -> stats.totals().workHours()).reversed())
                .toList();

        // Pojazdy
        Map<Long, List<SettledRouteRow>> byVehicle = groupBy(rows, SettledRouteRow::vehicleId);
        List<VehicleStats> vehicleStats = vehicles.stream()
                .map(vehicle -> {
                    Totals totals = totals(byVehicle.getOrDefault(vehicle.getId(), List.of()));
                    return new VehicleStats(vehicle.getId(), vehicle.getRegistrationNumber(), vehicle.getModel(),
                            vehicle.getVehicleType(), vehicle.getCurrentBase(),
                            round(Optional.ofNullable(vehicle.getTotalMileage()).orElse(0.0)), totals);
                })
                .sorted(Comparator.comparingDouble((VehicleStats stats) -> stats.totals().distanceKm()).reversed())
                .toList();

        // Klasy pojazdów
        List<TypeStats> typeStats = Arrays.stream(VehicleType.values())
                .map(type -> {
                    List<SettledRouteRow> ofType = rows.stream()
                            .filter(row -> Optional.ofNullable(vehicleById.get(row.vehicleId()))
                                    .map(Vehicle::getVehicleType).orElse(null) == type)
                            .toList();
                    int count = (int) vehicles.stream().filter(vehicle -> vehicle.getVehicleType() == type).count();
                    Totals totals = totals(ofType);
                    return new TypeStats(type, type.getDisplayName(), count, totals);
                })
                .toList();

        // Podsumowanie
        Totals totals = totals(rows);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        List.of(RouteEntity.STATUS_ASSIGNED, RouteEntity.STATUS_IN_PROGRESS, RouteEntity.STATUS_FINISHED, RouteEntity.STATUS_CANCELLED)
                .forEach(status -> byStatus.put(status, 0L));
        routeRepository.countByStatusCreatedBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
                .forEach(pair -> byStatus.put((String) pair[0], (Long) pair[1]));
        Summary summary = new Summary(totals, totals(previousRows), byStatus.values().stream().mapToLong(Long::longValue).sum(),
                byStatus, vehicles.size(), byVehicle.size(), drivers.size(), byDriver.size());

        String granularity = days <= 31 ? "DAY" : days <= 120 ? "WEEK" : "MONTH";
        List<PeriodPoint> timeline = timeline(rows, from, to, granularity);
        return new StatisticsReport(from, to, granularity, summary, driverStats, vehicleStats, typeStats, timeline,
                prices(totals));
    }

    /**
     * Sumuje wskaźniki tras.
     *
     * @param rows rozliczenia tras
     * @return sumy wskaźników
     */
    private Totals totals(List<SettledRouteRow> rows) {
        double distance = sum(rows, SettledRouteRow::distanceKm);
        double orderKm = sum(rows, SettledRouteRow::orderKm);
        double energy = sum(rows, SettledRouteRow::energyKWh);
        double publicKWh = sum(rows, SettledRouteRow::publicKWh);
        double depotKWh = sum(rows, SettledRouteRow::depotKWh);
        double depotCost = sum(rows, SettledRouteRow::depotCostPln);
        double publicCost = sum(rows, SettledRouteRow::publicCostPln);
        double driverCost = sum(rows, SettledRouteRow::driverCostPln);
        double totalCost = sum(rows, SettledRouteRow::totalCostPln);
        int stops = rows.stream().map(SettledRouteRow::chargingStops).filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
        int orders = rows.size();
        double energyCost = depotCost + publicCost;

        return new Totals(orders, round(distance), round(orderKm), round(energy), round(publicKWh), round(depotKWh),
                round(depotCost), round(publicCost), round(driverCost), round(totalCost),
                round(sum(rows, SettledRouteRow::workMinutes) / 60), round(sum(rows, SettledRouteRow::drivingMinutes) / 60),
                round(sum(rows, SettledRouteRow::chargingMinutes) / 60), stops,
                ratio(totalCost, distance), ratio(totalCost, orders), ratio(energyCost, distance),
                distance > 0 ? round(energy / distance * 100) : null, ratio(energyCost, depotKWh + publicKWh));
    }

    /**
     * Dzieli trasy na przedziały czasu do wykresu.
     *
     * @param rows rozliczenia tras
     * @param from pierwszy dzień okresu
     * @param to ostatni dzień okresu
     * @param granularity DAY, WEEK albo MONTH
     * @return wskaźniki w przedziałach
     */
    private List<PeriodPoint> timeline(List<SettledRouteRow> rows, LocalDate from, LocalDate to, String granularity) {
        Map<LocalDate, List<SettledRouteRow>> byStart = groupBy(rows, row -> periodStart(row.date().toLocalDate(), granularity));
        List<PeriodPoint> points = new ArrayList<>();
        for (LocalDate start = periodStart(from, granularity); !start.isAfter(to); start = nextPeriod(start, granularity)) {
            List<SettledRouteRow> inPeriod = byStart.getOrDefault(start, List.of());
            points.add(new PeriodPoint(periodLabel(start, granularity), start, inPeriod.size(),
                    round(sum(inPeriod, SettledRouteRow::distanceKm)),
                    round(sum(inPeriod, SettledRouteRow::depotCostPln) + sum(inPeriod, SettledRouteRow::publicCostPln)),
                    round(sum(inPeriod, SettledRouteRow::driverCostPln)),
                    round(sum(inPeriod, SettledRouteRow::totalCostPln))));
        }
        return points;
    }

    /**
     * Zwraca pierwszy dzień przedziału zawierającego datę.
     *
     * @param date data
     * @param granularity DAY, WEEK albo MONTH
     * @return pierwszy dzień przedziału
     */
    private static LocalDate periodStart(LocalDate date, String granularity) {
        return switch (granularity) {
            case "WEEK" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MONTH" -> date.withDayOfMonth(1);
            default -> date;
        };
    }

    /**
     * Zwraca początek następnego przedziału.
     *
     * @param start początek przedziału
     * @param granularity DAY, WEEK albo MONTH
     * @return początek następnego przedziału
     */
    private static LocalDate nextPeriod(LocalDate start, String granularity) {
        return switch (granularity) {
            case "WEEK" -> start.plusWeeks(1);
            case "MONTH" -> start.plusMonths(1);
            default -> start.plusDays(1);
        };
    }

    /**
     * Zwraca etykietę przedziału na wykresie.
     *
     * @param start początek przedziału
     * @param granularity DAY, WEEK albo MONTH
     * @return etykieta
     */
    private static String periodLabel(LocalDate start, String granularity) {
        Locale pl = Locale.forLanguageTag("pl");
        return switch (granularity) {
            case "WEEK" -> "tydz. " + String.format(pl, "%02d.%02d", start.getDayOfMonth(), start.getMonthValue());
            case "MONTH" -> String.format(pl, "%02d.%d", start.getMonthValue(), start.getYear());
            default -> String.format(pl, "%02d.%02d", start.getDayOfMonth(), start.getMonthValue());
        };
    }

    /**
     * Zbiera ceny energii z konfiguracji, tras i stacji.
     *
     * @param totals sumy wskaźników okresu
     * @return ceny energii
     */
    private EnergyPrices prices(Totals totals) {
        List<Double> stationPrices = stationRepository.findKnownPrices().stream().sorted().toList();
        Double median = null;
        if (!stationPrices.isEmpty()) {
            int middle = stationPrices.size() / 2;
            median = stationPrices.size() % 2 == 1 ? stationPrices.get(middle)
                    : (stationPrices.get(middle - 1) + stationPrices.get(middle)) / 2;
        }
        return new EnergyPrices(costModel.getDepotEnergyPrice(), costModel.getDefaultPublicEnergyPrice(),
                ratio(totals.publicCostPln(), totals.publicKWh()), totals.avgEnergyPrice(), stationPrices.size(),
                stationPrices.isEmpty() ? null : round(stationPrices.getFirst()), median == null ? null : round(median),
                stationPrices.isEmpty() ? null : round(stationPrices.getLast()),
                round(costModel.getDriverCostPerMinute() * 60));
    }

    /**
     * Grupuje trasy według klucza, pomijając puste klucze.
     *
     * @param rows rozliczenia tras
     * @param key funkcja klucza
     * @param <K> typ klucza
     * @return trasy według klucza
     */
    private static <K> Map<K, List<SettledRouteRow>> groupBy(List<SettledRouteRow> rows, Function<SettledRouteRow, K> key) {
        Map<K, List<SettledRouteRow>> groups = new HashMap<>();
        rows.stream().filter(row -> key.apply(row) != null)
                .forEach(row -> groups.computeIfAbsent(key.apply(row), ignored -> new ArrayList<>()).add(row));
        return groups;
    }

    /**
     * Sumuje wartość po trasach, pomijając puste.
     *
     * @param rows rozliczenia tras
     * @param value funkcja wartości
     * @return suma
     */
    private static double sum(List<SettledRouteRow> rows, Function<SettledRouteRow, Double> value) {
        return rows.stream().map(value).filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();
    }

    /**
     * Dzieli wartości, zwraca null przy zerowym mianowniku.
     *
     * @param value licznik
     * @param base mianownik
     * @return iloraz zaokrąglony albo null
     */
    private static Double ratio(double value, double base) {
        return base > 0 ? round(value / base) : null;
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
