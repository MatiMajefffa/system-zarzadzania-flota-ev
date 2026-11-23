package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.BaseLocation;
import com.evfleet.systemzarzadzaniaflotaev.model.ChargingTask;
import com.evfleet.systemzarzadzaniaflotaev.model.DriverNotification;
import com.evfleet.systemzarzadzaniaflotaev.model.Report;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.RouteEntity;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.model.Vehicle;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.repository.BaseLocationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingTaskRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.DriverNotificationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ReportRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

// Zarządza ładowarkami w bazach, kolejką i zadaniami podłączenia
@Service
@RequiredArgsConstructor
public class BaseChargingService {

    public static final String NOTIFICATION_TYPE = "PODLACZENIE_DO_LADOWARKI";

    private final BaseLocationRepository baseRepository;
    private final VehicleRepository vehicleRepository;
    private final ChargingTaskRepository taskRepository;
    private final ReportRepository reportRepository;
    private final DriverNotificationRepository driverNotificationRepository;
    private final UserRepository userRepository;
    private final RouteEntityRepository routeRepository;
    private final BatterySimulationService batterySimulationService;

    // Pojazd w kolejce do ładowarki
    public record QueuedVehicle(Long vehicleId, String registrationNumber, int stateOfCharge, LocalDateTime queuedAt,
                                Long taskId, String taskDriverId, String taskDriverName) {
    }

    // Pojazd ładujący się w bazie
    public record ChargingVehicle(Long vehicleId, String registrationNumber, int stateOfCharge, LocalDateTime chargingEndsAt) {
    }

    // Stan ładowarek w bazie
    public record BaseChargingStatus(Long baseId, String baseName, int chargerCount, double chargerPowerKW, int freeChargers,
                                     List<ChargingVehicle> charging, List<QueuedVehicle> queue) {
    }

    // Zadanie podłączenia dla frontendu
    public record ChargingTaskDto(Long id, Long vehicleId, String vehicleRegistration, String baseName, String employeeId,
                                  String driverName, String status, LocalDateTime createdAt, LocalDateTime completedAt) {
    }

    // Ujednolica nazwę bazy (bez przedrostka "Baza")
    static String normalizeBaseName(String name) {
        if (name == null) {
            return "";
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return normalized.startsWith("baza ") ? normalized.substring("baza ".length()).trim() : normalized;
    }

    // Zwraca nazwę bazy w formie "w Bazie X"
    static String inBase(BaseLocation base) {
        String name = base.getName();
        return name.startsWith("Baza ") ? "w Bazie " + name.substring("Baza ".length()) : "w bazie " + name;
    }

    // Zmienia pierwszą literę na wielką
    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    // Zwraca bazę po nazwie
    public Optional<BaseLocation> findBase(String baseName) {
        String normalized = normalizeBaseName(baseName);
        return baseRepository.findAll().stream()
                .filter(base -> normalizeBaseName(base.getName()).equals(normalized))
                .findFirst();
    }

    // Zwraca pojazdy z bazy o danym statusie
    private List<Vehicle> vehiclesInBase(BaseLocation base, VehicleStatus status) {
        String normalized = normalizeBaseName(base.getName());
        return vehicleRepository.findByStatus(status).stream()
                .filter(vehicle -> normalizeBaseName(vehicle.getCurrentBase()).equals(normalized))
                .toList();
    }

    // Zwraca liczbę wolnych ładowarek w bazie
    private int freeChargers(BaseLocation base) {
        return Math.max(0, base.effectiveChargerCount() - vehiclesInBase(base, VehicleStatus.LADOWANIE).size());
    }

    // Po powrocie z trasy ładuje pojazd albo dodaje go do kolejki
    @Transactional
    public void handleReturnedVehicle(Vehicle vehicle) {
        if (vehicle.getStateOfCharge() >= BatterySimulationService.AUTO_CHARGE_THRESHOLD_PERCENT) {
            vehicle.setStatus(VehicleStatus.DOSTEPNY);
            return;
        }
        Optional<BaseLocation> base = findBase(vehicle.getCurrentBase());
        if (base.isEmpty()) {
            // Ładuje pojazd z bazy spoza listy mocą domyślną
            batterySimulationService.startCharging(vehicle, BaseLocation.DEFAULT_CHARGER_POWER_KW);
            return;
        }
        if (freeChargers(base.get()) > 0) {
            batterySimulationService.startCharging(vehicle, base.get().effectiveChargerPowerKW());
        } else {
            enqueue(vehicle, base.get());
        }
    }

    // Dodaje pojazd do kolejki i powiadamia menedżera
    private void enqueue(Vehicle vehicle, BaseLocation base) {
        vehicle.setStatus(VehicleStatus.OCZEKUJE_NA_LADOWANIE);
        vehicle.setChargingQueuedAt(LocalDateTime.now());
        notifyManagers(vehicle.getRegistrationNumber(), String.format(Locale.forLanguageTag("pl"),
                "Pojazd %s (%d%% baterii) czeka w kolejce do ładowarki %s: wszystkie stanowiska (%d) są zajęte.",
                vehicle.getRegistrationNumber(), vehicle.getStateOfCharge(), inBase(base), base.effectiveChargerCount()));
    }

    // Uruchamia ładowanie na prośbę menedżera albo dodaje pojazd do kolejki
    @Transactional
    public Vehicle startManualCharging(Long vehicleId) {
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono pojazdu."));
        boolean canCharge = vehicle.getStatus() == VehicleStatus.DOSTEPNY || vehicle.getStatus() == VehicleStatus.OCZEKUJE_NA_LADOWANIE;
        if (!canCharge || vehicle.getStateOfCharge() >= 100) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tego pojazdu nie można teraz ładować.");
        }

        Optional<BaseLocation> base = findBase(vehicle.getCurrentBase());
        if (base.isEmpty()) {
            batterySimulationService.startCharging(vehicle, BaseLocation.DEFAULT_CHARGER_POWER_KW);
        } else if (freeChargers(base.get()) > 0) {
            batterySimulationService.startCharging(vehicle, base.get().effectiveChargerPowerKW());
            cancelActiveTasks(vehicle.getId());
        } else if (vehicle.getStatus() == VehicleStatus.DOSTEPNY) {
            enqueue(vehicle, base.get());
        } else {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Wszystkie ładowarki " + inBase(base.get()) + " są zajęte. Pojazd nadal czeka w kolejce.");
        }
        return vehicleRepository.save(vehicle);
    }

    // Po zwolnieniu ładowarki powiadamia menedżera o pojeździe z kolejki
    @EventListener
    public void onChargingFinished(BatterySimulationService.ChargingFinishedEvent event) {
        findBase(event.baseName()).ifPresent(base -> {
            List<Vehicle> queue = queue(base);
            if (queue.isEmpty()) {
                return;
            }
            Vehicle next = queue.get(0);
            boolean hasTask = taskRepository.existsByVehicleIdAndStatusIn(next.getId(), ChargingTask.ACTIVE_STATUSES);
            notifyManagers(next.getRegistrationNumber(), String.format(Locale.forLanguageTag("pl"),
                    "%s zwolniła się ładowarka (%s skończył ładowanie). W kolejce czeka %s (%d%% baterii)%s.",
                    capitalize(inBase(base)), event.registrationNumber(), next.getRegistrationNumber(), next.getStateOfCharge(),
                    hasTask ? ", podłączenie jest już zlecone kierowcy" : ": zleć kierowcy podłączenie"));
        });
    }

    // Zwraca kolejkę pojazdów w bazie od najdłużej czekającego
    private List<Vehicle> queue(BaseLocation base) {
        return vehiclesInBase(base, VehicleStatus.OCZEKUJE_NA_LADOWANIE).stream()
                .sorted(Comparator.comparing(Vehicle::getChargingQueuedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    // Zwraca stan ładowarek i kolejek we wszystkich bazach
    public List<BaseChargingStatus> getStatus() {
        List<ChargingTask> activeTasks = taskRepository.findByStatusInOrderByCreatedAtAsc(ChargingTask.ACTIVE_STATUSES);
        return baseRepository.findAll().stream()
                .sorted(Comparator.comparing(BaseLocation::getName))
                .map(base -> new BaseChargingStatus(base.getId(), base.getName(), base.effectiveChargerCount(),
                        base.effectiveChargerPowerKW(), freeChargers(base),
                        vehiclesInBase(base, VehicleStatus.LADOWANIE).stream()
                                .map(v -> new ChargingVehicle(v.getId(), v.getRegistrationNumber(), v.getStateOfCharge(), v.getChargingEndsAt()))
                                .toList(),
                        queue(base).stream()
                                .map(v -> {
                                    Optional<ChargingTask> task = activeTasks.stream().filter(t -> t.getVehicleId().equals(v.getId())).findFirst();
                                    return new QueuedVehicle(v.getId(), v.getRegistrationNumber(), v.getStateOfCharge(), v.getChargingQueuedAt(),
                                            task.map(ChargingTask::getId).orElse(null),
                                            task.map(ChargingTask::getEmployeeId).orElse(null),
                                            task.map(t -> driverName(t.getEmployeeId())).orElse(null));
                                })
                                .toList()))
                .toList();
    }

    // Zleca kierowcy z bazy podłączenie pojazdu z kolejki
    @Transactional
    public ChargingTaskDto assignTask(Long vehicleId, String employeeId) {
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono pojazdu."));
        if (vehicle.getStatus() != VehicleStatus.OCZEKUJE_NA_LADOWANIE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ten pojazd nie czeka na ładowarkę.");
        }
        if (taskRepository.existsByVehicleIdAndStatusIn(vehicleId, ChargingTask.ACTIVE_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Podłączenie tego pojazdu jest już zlecone.");
        }
        BaseLocation base = findBase(vehicle.getCurrentBase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Nie znaleziono bazy pojazdu."));

        User driver = findDriver(employeeId);
        if (driver.getBaseId() == null || !driver.getBaseId().equals(base.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kierowca nie jest przypisany do tej bazy (" + base.getName() + ").");
        }
        if (routeRepository.existsByEmployeeIdAndStatusIn(employeeId, RouteEntity.ACTIVE_STATUSES)
                || taskRepository.existsByEmployeeIdAndStatusIn(employeeId, ChargingTask.ACTIVE_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ten kierowca ma już aktywne zlecenie.");
        }

        ChargingTask task = new ChargingTask();
        task.setVehicleId(vehicle.getId());
        task.setVehicleRegistration(vehicle.getRegistrationNumber());
        task.setBaseName(base.getName());
        task.setEmployeeId(employeeId);
        taskRepository.save(task);

        DriverNotification notification = new DriverNotification();
        notification.setEmployeeId(employeeId);
        notification.setType(NOTIFICATION_TYPE);
        notification.setVehicleRegistration(vehicle.getRegistrationNumber());
        notification.setDescription("Podstaw pojazd " + vehicle.getRegistrationNumber() + " pod ładowarkę "
                + inBase(base) + " i podłącz go. Po podłączeniu potwierdź w panelu kierowcy.");
        driverNotificationRepository.save(notification);
        return toDto(task);
    }

    // Potwierdza podłączenie i uruchamia ładowanie, jeśli ładowarka jest wolna
    @Transactional
    public ChargingTaskDto completeTask(Long taskId, String employeeId) {
        ChargingTask task = taskRepository.findById(taskId)
                .filter(t -> t.getEmployeeId().equals(employeeId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono zadania."));
        if (!ChargingTask.STATUS_ASSIGNED.equals(task.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "To zadanie jest już zamknięte.");
        }
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(task.getVehicleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono pojazdu."));
        if (vehicle.getStatus() != VehicleStatus.OCZEKUJE_NA_LADOWANIE) {
            // Zamyka nieaktualne zadanie
            close(task, ChargingTask.STATUS_CANCELLED);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ten pojazd nie czeka już na ładowarkę. Zadanie zostało zamknięte.");
        }
        BaseLocation base = findBase(vehicle.getCurrentBase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Nie znaleziono bazy pojazdu."));
        if (freeChargers(base) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Wszystkie ładowarki " + inBase(base) + " są nadal zajęte. Podłącz pojazd, gdy któraś się zwolni.");
        }

        batterySimulationService.startCharging(vehicle, base.effectiveChargerPowerKW());
        vehicleRepository.save(vehicle);
        close(task, ChargingTask.STATUS_DONE);
        notifyManagers(vehicle.getRegistrationNumber(), "Kierowca " + driverName(employeeId) + " podłączył pojazd "
                + vehicle.getRegistrationNumber() + " do ładowarki " + inBase(base) + ".");
        return toDto(task);
    }

    // Anuluje zadanie podłączenia i powiadamia kierowcę
    @Transactional
    public ChargingTaskDto cancelTask(Long taskId) {
        ChargingTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono zadania."));
        if (!ChargingTask.STATUS_ASSIGNED.equals(task.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "To zadanie jest już zamknięte.");
        }
        close(task, ChargingTask.STATUS_CANCELLED);

        DriverNotification notification = new DriverNotification();
        notification.setEmployeeId(task.getEmployeeId());
        notification.setType(NOTIFICATION_TYPE);
        notification.setVehicleRegistration(task.getVehicleRegistration());
        notification.setDescription("Anulowano zadanie podłączenia pojazdu " + task.getVehicleRegistration() + " do ładowarki.");
        driverNotificationRepository.save(notification);
        return toDto(task);
    }

    // Zwraca aktywne zadania kierowcy
    public List<ChargingTaskDto> getTasksForDriver(String employeeId) {
        return taskRepository.findByEmployeeIdAndStatusInOrderByCreatedAtAsc(employeeId, ChargingTask.ACTIVE_STATUSES).stream()
                .map(this::toDto)
                .toList();
    }

    // Anuluje aktywne zadania pojazdu
    private void cancelActiveTasks(Long vehicleId) {
        taskRepository.findByStatusInOrderByCreatedAtAsc(ChargingTask.ACTIVE_STATUSES).stream()
                .filter(task -> task.getVehicleId().equals(vehicleId))
                .forEach(task -> close(task, ChargingTask.STATUS_CANCELLED));
    }

    // Zamyka zadanie z podanym statusem
    private void close(ChargingTask task, String status) {
        task.setStatus(status);
        task.setCompletedAt(LocalDateTime.now());
        taskRepository.save(task);
    }

    // Zwraca kierowcę po ID
    private User findDriver(String employeeId) {
        try {
            return userRepository.findById(Long.valueOf(employeeId))
                    .filter(user -> user.getRole() == Role.DRIVER)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Wybrany użytkownik nie jest kierowcą."));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nieprawidłowe ID kierowcy.");
        }
    }

    // Zwraca imię i nazwisko kierowcy
    private String driverName(String employeeId) {
        try {
            return userRepository.findById(Long.valueOf(employeeId))
                    .map(user -> user.getFirstName() != null ? user.getFirstName() + " " + user.getLastName() : user.getEmail())
                    .orElse("ID: " + employeeId);
        } catch (NumberFormatException e) {
            return "ID: " + employeeId;
        }
    }

    // Zapisuje powiadomienie dla menedżera
    private void notifyManagers(String vehicleRegistration, String description) {
        reportRepository.save(Report.builder()
                .description(description)
                .type(Report.TYPE_BASE_CHARGING)
                .vehicleRegistration(vehicleRegistration)
                .build());
    }

    // Zamienia zadanie na DTO
    private ChargingTaskDto toDto(ChargingTask task) {
        return new ChargingTaskDto(task.getId(), task.getVehicleId(), task.getVehicleRegistration(), task.getBaseName(),
                task.getEmployeeId(), driverName(task.getEmployeeId()), task.getStatus(), task.getCreatedAt(), task.getCompletedAt());
    }
}
