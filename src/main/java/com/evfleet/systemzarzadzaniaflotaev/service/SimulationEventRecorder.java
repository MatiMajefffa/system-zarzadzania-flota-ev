package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.BaseLocation;
import com.evfleet.systemzarzadzaniaflotaev.model.ChargingTask;
import com.evfleet.systemzarzadzaniaflotaev.model.DriverNotification;
import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingTaskRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.DriverNotificationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ReportRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Zapisuje zdarzenia z symulacji floty: powiadomienia, zgłoszenia kierowców, wiadomości menedżera
 * i zadania podłączenia do ładowarki. Treści i typy są takie same jak w aplikacji.
 */
@Component
public class SimulationEventRecorder {

    /** Status: przeczytane. */
    private static final String READ = "ODCZYTANY";
    /** Status: nieprzeczytane. */
    private static final String UNREAD = "NIEODCZYTANY";

    /** Usterki zgłaszane przez kierowców. */
    private static final List<String> ISSUES = List.of(
            "Kontrolka ciśnienia w oponach świeci się po dłuższej jeździe.",
            "Słychać stuki z przedniego zawieszenia na nierównościach.",
            "Wycieraczki zostawiają smugi, trzeba wymienić pióra.",
            "Klimatyzacja słabo chłodzi kabinę.",
            "Pęknięte lusterko boczne po stronie kierowcy.",
            "Komunikat o błędzie ładowarki pokładowej, ładowanie DC działa.",
            "Rysa na tylnym zderzaku po manewrowaniu na parkingu klienta.",
            "Nie działa jedna z lamp tylnych.",
            "Ekran multimediów zawiesza się przy uruchamianiu nawigacji.",
            "Hamulec postojowy zgłasza błąd przy włączaniu.");

    /** Zgłoszenia SOS. */
    private static final List<String> SOS = List.of(
            "Kolizja na parkingu klienta, bez osób rannych. Potrzebna pomoc przy dokumentacji.",
            "Przebita opona, auto stoi na poboczu. Potrzebna pomoc drogowa.",
            "Auto nie daje się uruchomić po postoju, błąd układu wysokiego napięcia.");

    /** Wiadomości menedżera do kierowców. */
    private static final List<String> MESSAGES = List.of(
            "Przypominam o sprawdzeniu ciśnienia w oponach przed wyjazdem.",
            "Od jutra zmiana organizacji ruchu przy bazie, wyjazd bramą boczną.",
            "Proszę zgłaszać każdą usterkę od razu w aplikacji.",
            "W piątek szkolenie z bezpiecznej jazdy, szczegóły u kierownika bazy.",
            "Pamiętaj o zdjęciu licznika przy zwrocie auta.",
            "Uwaga na roboty drogowe na DK86, możliwe opóźnienia.",
            "Proszę nie zostawiać aut z baterią poniżej 20% bez podłączenia.",
            "Dziękuję za sprawną pracę w tym tygodniu.");

    private final ReportRepository reportRepository;
    private final DriverNotificationRepository notificationRepository;
    private final ChargingTaskRepository taskRepository;
    private final double issueProbability;
    private final double sosProbability;
    private final double messageProbability;
    private final double chargingTaskProbability;

    /**
     * Tworzy rejestrator zdarzeń.
     *
     * @param reportRepository repozytorium zgłoszeń
     * @param notificationRepository repozytorium powiadomień kierowców
     * @param taskRepository repozytorium zadań ładowania
     * @param issueProbability szansa usterki na trasę
     * @param sosProbability szansa SOS na trasę
     * @param messageProbability szansa wiadomości menedżera na bazę dziennie
     * @param chargingTaskProbability szansa zlecenia podłączenia auta czekającego na ładowarkę
     */
    public SimulationEventRecorder(ReportRepository reportRepository, DriverNotificationRepository notificationRepository,
                                   ChargingTaskRepository taskRepository,
                                   @Value("${application.simulation.fleet.issue-probability}") double issueProbability,
                                   @Value("${application.simulation.fleet.sos-probability}") double sosProbability,
                                   @Value("${application.simulation.fleet.message-probability}") double messageProbability,
                                   @Value("${application.simulation.fleet.charging-task-probability}") double chargingTaskProbability) {
        this.reportRepository = reportRepository;
        this.notificationRepository = notificationRepository;
        this.taskRepository = taskRepository;
        this.issueProbability = issueProbability;
        this.sosProbability = sosProbability;
        this.messageProbability = messageProbability;
        this.chargingTaskProbability = chargingTaskProbability;
    }

    /**
     * Zapisuje zdarzenia trasy: zlecenie i statusy (tylko dla ostatnich dni) oraz losową usterkę albo SOS.
     *
     * @param route zakończona trasa
     * @param driver kierowca
     * @param withRouteStatus czy zapisać zlecenie i statusy trasy
     * @param unreadFrom od tej chwili zdarzenia są nieprzeczytane
     * @param random generator losowy
     */
    public void recordRoute(RouteEntity route, User driver, boolean withRouteStatus, LocalDateTime unreadFrom, Random random) {
        String driverName = name(driver);
        String trip = route.getStartAddress() + " → " + route.getEndAddress();
        if (withRouteStatus) {
            notify(route.getEmployeeId(), route.getId(), "ZLECENIE_TRASY", route.getVehicleRegistrationNumber(),
                    "Zlecono Ci nową trasę: " + trip, route.getCreatedAt(), unreadFrom);
            String suffix = ". Kierowca: " + driverName + " (ID: " + driver.getId() + ")";
            report(Report.TYPE_ROUTE_STATUS, "Rozpoczęto trasę " + trip + suffix, route, route.getStartedAt(), unreadFrom);
            report(Report.TYPE_ROUTE_STATUS, "Dotarcie do celu na trasie " + trip + suffix, route, route.getArrivedAt(), unreadFrom);
            report(Report.TYPE_ROUTE_STATUS, "Pojazd wrócił do bazy " + route.getReturnBaseName() + " po trasie " + trip + suffix,
                    route, route.getFinishedAt(), unreadFrom);
        }

        double roll = random.nextDouble();
        LocalDateTime during = between(route.getStartedAt(), route.getFinishedAt(), random);
        if (roll < sosProbability) {
            report(Report.TYPE_SOS, pick(SOS, random), route, during, unreadFrom);
        } else if (roll < sosProbability + issueProbability) {
            report(Report.TYPE_ISSUE, pick(ISSUES, random), route, during, unreadFrom);
        }
    }

    /**
     * Zapisuje kolejkę do ładowarki w bazie; czasem menedżer zleca kierowcy podłączenie auta.
     *
     * @param vehicle auto
     * @param base baza
     * @param returnedAt chwila powrotu auta
     * @param chargeStart chwila zwolnienia ładowarki
     * @param soc stan baterii przy powrocie [%]
     * @param baseDrivers kierowcy bazy
     * @param unreadFrom od tej chwili zdarzenia są nieprzeczytane
     * @param random generator losowy
     */
    public void recordChargerQueue(Vehicle vehicle, BaseLocation base, LocalDateTime returnedAt, LocalDateTime chargeStart,
                                   int soc, List<User> baseDrivers, LocalDateTime unreadFrom, Random random) {
        String inBase = "w bazie " + base.getName().replaceFirst("^Baza ", "");
        Report queued = Report.builder()
                .description(String.format(Locale.forLanguageTag("pl"),
                        "Pojazd %s (%d%% baterii) czeka w kolejce do ładowarki %s: wszystkie stanowiska (%d) są zajęte.",
                        vehicle.getRegistrationNumber(), soc, inBase, base.effectiveChargerCount()))
                .type(Report.TYPE_BASE_CHARGING)
                .vehicleRegistration(vehicle.getRegistrationNumber())
                .createdAt(returnedAt)
                .status(status(returnedAt, unreadFrom))
                .build();
        reportRepository.save(queued);

        if (baseDrivers.isEmpty() || random.nextDouble() >= chargingTaskProbability
                || Duration.between(returnedAt, chargeStart).toMinutes() < 10) {
            return;
        }
        // Menedżer zleca podłączenie kierowcy z bazy, kierowca podłącza auto po zwolnieniu ładowarki
        User driver = baseDrivers.get(random.nextInt(baseDrivers.size()));
        LocalDateTime assignedAt = returnedAt.plusMinutes(5);
        ChargingTask task = new ChargingTask();
        task.setVehicleId(vehicle.getId());
        task.setVehicleRegistration(vehicle.getRegistrationNumber());
        task.setBaseName(base.getName());
        task.setEmployeeId(String.valueOf(driver.getId()));
        task.setStatus(ChargingTask.STATUS_DONE);
        task.setCreatedAt(assignedAt);
        task.setCompletedAt(chargeStart);
        taskRepository.save(task);

        notify(String.valueOf(driver.getId()), null, BaseChargingService.NOTIFICATION_TYPE, vehicle.getRegistrationNumber(),
                "Podstaw pojazd " + vehicle.getRegistrationNumber() + " pod ładowarkę " + inBase
                        + " i podłącz go. Po podłączeniu potwierdź w panelu kierowcy.", assignedAt, unreadFrom);
        reportRepository.save(Report.builder()
                .description("Kierowca " + name(driver) + " podłączył pojazd " + vehicle.getRegistrationNumber()
                        + " do ładowarki " + inBase + ".")
                .type(Report.TYPE_BASE_CHARGING)
                .vehicleRegistration(vehicle.getRegistrationNumber())
                .createdAt(chargeStart)
                .status(status(chargeStart, unreadFrom))
                .build());
    }

    /**
     * Czasem wysyła wiadomość menedżera do losowego kierowcy bazy.
     *
     * @param baseDrivers kierowcy bazy
     * @param time chwila wysłania
     * @param unreadFrom od tej chwili zdarzenia są nieprzeczytane
     * @param random generator losowy
     */
    public void maybeSendMessage(List<User> baseDrivers, LocalDateTime time, LocalDateTime unreadFrom, Random random) {
        if (baseDrivers.isEmpty() || random.nextDouble() >= messageProbability) {
            return;
        }
        User driver = baseDrivers.get(random.nextInt(baseDrivers.size()));
        boolean important = random.nextDouble() < 0.2;
        notify(String.valueOf(driver.getId()), null, important ? "WAZNA_WIADOMOSC" : "WIADOMOSC", null,
                (important ? "Ważna wiadomość od menedżera: " : "Wiadomość od menedżera: ") + pick(MESSAGES, random),
                time, unreadFrom);
    }

    /**
     * Zapisuje powiadomienie kierowcy.
     *
     * @param employeeId ID kierowcy
     * @param routeId ID trasy albo null
     * @param type typ powiadomienia
     * @param registration numer rejestracyjny albo null
     * @param description treść
     * @param time chwila powiadomienia
     * @param unreadFrom od tej chwili powiadomienia są nieprzeczytane
     */
    private void notify(String employeeId, Long routeId, String type, String registration, String description,
                        LocalDateTime time, LocalDateTime unreadFrom) {
        DriverNotification notification = new DriverNotification();
        notification.setEmployeeId(employeeId);
        notification.setRouteId(routeId);
        notification.setType(type);
        notification.setVehicleRegistration(registration);
        notification.setDescription(description);
        notification.setCreatedAt(time);
        notification.setStatus(status(time, unreadFrom));
        notificationRepository.save(notification);
    }

    /**
     * Zapisuje zgłoszenie dla menedżera.
     *
     * @param type typ zgłoszenia
     * @param description treść
     * @param route trasa
     * @param time chwila zgłoszenia
     * @param unreadFrom od tej chwili zgłoszenia są nieprzeczytane
     */
    private void report(String type, String description, RouteEntity route, LocalDateTime time, LocalDateTime unreadFrom) {
        reportRepository.save(Report.builder()
                .description(description)
                .type(type)
                .employeeId(route.getEmployeeId())
                .vehicleRegistration(route.getVehicleRegistrationNumber())
                .createdAt(time)
                .status(status(time, unreadFrom))
                .build());
    }

    /**
     * Zwraca status przeczytania zależnie od daty.
     *
     * @param time chwila zdarzenia
     * @param unreadFrom od tej chwili zdarzenia są nieprzeczytane
     * @return ODCZYTANY albo NIEODCZYTANY
     */
    private static String status(LocalDateTime time, LocalDateTime unreadFrom) {
        return time.isBefore(unreadFrom) ? READ : UNREAD;
    }

    /**
     * Zwraca losową chwilę między dwiema chwilami.
     *
     * @param from początek
     * @param to koniec
     * @param random generator losowy
     * @return losowa chwila
     */
    private static LocalDateTime between(LocalDateTime from, LocalDateTime to, Random random) {
        long seconds = Math.max(1, Duration.between(from, to).toSeconds());
        return from.plusSeconds((long) (random.nextDouble() * seconds));
    }

    /**
     * Zwraca losowy element listy.
     *
     * @param items lista
     * @param random generator losowy
     * @return element listy
     */
    private static String pick(List<String> items, Random random) {
        return items.get(random.nextInt(items.size()));
    }

    /**
     * Zwraca imię i nazwisko kierowcy.
     *
     * @param driver kierowca
     * @return imię i nazwisko
     */
    private static String name(User driver) {
        return driver.getFirstName() + " " + driver.getLastName();
    }
}
