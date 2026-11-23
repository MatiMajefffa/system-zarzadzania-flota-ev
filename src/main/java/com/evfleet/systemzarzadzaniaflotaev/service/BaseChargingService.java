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

/**
 * Ładowarki w bazach floty. Każda baza ma ograniczoną liczbę stanowisk: auto wracające z niską baterią
 * od razu się ładuje, jeśli stanowisko jest wolne, a w przeciwnym razie czeka w kolejce bazy.
 * Gdy stanowisko się zwolni, menedżer zleca kierowcy podstawienie i podłączenie auta z kolejki.
 */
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

    public record QueuedVehicle(Long vehicleId, String registrationNumber, int stateOfCharge, LocalDateTime queuedAt,
                                Long taskId, String taskDriverId, String taskDriverName) {
    }

    public record ChargingVehicle(Long vehicleId, String registrationNumber, int stateOfCharge, LocalDateTime chargingEndsAt) {
    }

    public record BaseChargingStatus(Long baseId, String baseName, int chargerCount, double chargerPowerKW, int freeChargers,
                                     List<ChargingVehicle> charging, List<QueuedVehicle> queue) {
    }

    public record ChargingTaskDto(Long id, Long vehicleId, String vehicleRegistration, String baseName, String employeeId,
                                  String driverName, String status, LocalDateTime createdAt, LocalDateTime completedAt) {
    }

    // Pojazdy mają zapisane bazy zarówno jako "Gliwice", jak i "Baza Gliwice"
    static String normalizeBaseName(String name) {
        if (name == null) {
            return "";
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return normalized.startsWith("baza ") ? normalized.substring("baza ".length()).trim() : normalized;
    }

    // "w Bazie Katowice" dla nazw zaczynających się od "Baza", w przeciwnym razie "w bazie X"
    static String inBase(BaseLocation base) {
        String name = base.getName();
        return name.startsWith("Baza ") ? "w Bazie " + name.substring("Baza ".length()) : "w bazie " + name;
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    public Optional<BaseLocation> findBase(String baseName) {
        String normalized = normalizeBaseName(baseName);
        return baseRepository.findAll().stream()
                .filter(base -> normalizeBaseName(base.getName()).equals(normalized))
                .findFirst();
    }

    private List<Vehicle> vehiclesInBase(BaseLocation base, VehicleStatus status) {
        String normalized = normalizeBaseName(base.getName());
        return vehicleRepository.findByStatus(status).stream()
                .filter(vehicle -> normalizeBaseName(vehicle.getCurrentBase()).equals(normalized))
                .toList();
    }

    private int freeChargers(BaseLocation base) {
        return Math.max(0, base.effectiveChargerCount() - vehiclesInBase(base, VehicleStatus.LADOWANIE).size());
    }

    /**
     * Pojazd wrócił do bazy po trasie. Przy niskiej baterii kierowca podłącza go od razu, jeśli jest wolne
     * stanowisko; gdy wszystkie są zajęte, pojazd trafia do kolejki i jest wyłączony z planowania tras.
     */
    @Transactional
    public void handleReturnedVehicle(Vehicle vehicle) {
        if (vehicle.getStateOfCharge() >= BatterySimulationService.AUTO_CHARGE_THRESHOLD_PERCENT) {
            vehicle.setStatus(VehicleStatus.DOSTEPNY);
            return;
        }
        Optional<BaseLocation> base = findBase(vehicle.getCurrentBase());
        if (base.isEmpty()) {
            // Baza spoza listy: nie znamy jej ładowarek, więc ładujemy jak dotąd
            batterySimulationService.startCharging(vehicle, BaseLocation.DEFAULT_CHARGER_POWER_KW);
            return;
        }
        if (freeChargers(base.get()) > 0) {
            batterySimulationService.startCharging(vehicle, base.get().effectiveChargerPowerKW());
        } else {
            enqueue(vehicle, base.get());
        }
    }

    private void enqueue(Vehicle vehicle, BaseLocation base) {
        vehicle.setStatus(VehicleStatus.OCZEKUJE_NA_LADOWANIE);
        vehicle.setChargingQueuedAt(LocalDateTime.now());
        notifyManagers(vehicle.getRegistrationNumber(), String.format(Locale.forLanguageTag("pl"),
                "Pojazd %s (%d%% baterii) czeka w kolejce do ładowarki %s: wszystkie stanowiska (%d) są zajęte.",
                vehicle.getRegistrationNumber(), vehicle.getStateOfCharge(), inBase(base), base.effectiveChargerCount()));
    }

    /**
     * Ładowanie uruchomione przez menedżera. Gdy w bazie nie ma wolnego stanowiska, pojazd trafia do kolejki.
     */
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

    // Zwolniło się stanowisko: menedżer dowiaduje się, które auto z kolejki można teraz podłączyć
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

    private List<Vehicle> queue(BaseLocation base) {
        return vehiclesInBase(base, VehicleStatus.OCZEKUJE_NA_LADOWANIE).stream()
                .sorted(Comparator.comparing(Vehicle::getChargingQueuedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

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

    /**
     * Menedżer zleca kierowcy z tej samej bazy podstawienie auta z kolejki pod ładowarkę.
     */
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

    /**
     * Kierowca potwierdza podłączenie. Ładowanie startuje tylko wtedy, gdy stanowisko nadal jest wolne.
     */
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
            // Pojazd został już podłączony inaczej (np. przez menedżera), więc zadanie jest nieaktualne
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

    public List<ChargingTaskDto> getTasksForDriver(String employeeId) {
        return taskRepository.findByEmployeeIdAndStatusInOrderByCreatedAtAsc(employeeId, ChargingTask.ACTIVE_STATUSES).stream()
                .map(this::toDto)
                .toList();
    }

    private void cancelActiveTasks(Long vehicleId) {
        taskRepository.findByStatusInOrderByCreatedAtAsc(ChargingTask.ACTIVE_STATUSES).stream()
                .filter(task -> task.getVehicleId().equals(vehicleId))
                .forEach(task -> close(task, ChargingTask.STATUS_CANCELLED));
    }

    private void close(ChargingTask task, String status) {
        task.setStatus(status);
        task.setCompletedAt(LocalDateTime.now());
        taskRepository.save(task);
    }

    private User findDriver(String employeeId) {
        try {
            return userRepository.findById(Long.valueOf(employeeId))
                    .filter(user -> user.getRole() == Role.DRIVER)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Wybrany użytkownik nie jest kierowcą."));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nieprawidłowe ID kierowcy.");
        }
    }

    private String driverName(String employeeId) {
        try {
            return userRepository.findById(Long.valueOf(employeeId))
                    .map(user -> user.getFirstName() != null ? user.getFirstName() + " " + user.getLastName() : user.getEmail())
                    .orElse("ID: " + employeeId);
        } catch (NumberFormatException e) {
            return "ID: " + employeeId;
        }
    }

    // Powiadomienia menedżera to zgłoszenia widoczne w panelu "Powiadomienia"
    private void notifyManagers(String vehicleRegistration, String description) {
        reportRepository.save(Report.builder()
                .description(description)
                .type(Report.TYPE_BASE_CHARGING)
                .vehicleRegistration(vehicleRegistration)
                .build());
    }

    private ChargingTaskDto toDto(ChargingTask task) {
        return new ChargingTaskDto(task.getId(), task.getVehicleId(), task.getVehicleRegistration(), task.getBaseName(),
                task.getEmployeeId(), driverName(task.getEmployeeId()), task.getStatus(), task.getCreatedAt(), task.getCompletedAt());
    }
}
