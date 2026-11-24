package com.evfleet.systemzarzadzaniaflotaev.dto;

import com.evfleet.systemzarzadzaniaflotaev.model.VehicleStatus;
import com.evfleet.systemzarzadzaniaflotaev.model.VehicleType;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Pojazd wysyłany do frontendu. */
@Getter
@Setter
public class VehicleDto {

    /** ID pojazdu. */
    private Long id;
    /** Czy pojazd jest zablokowany. */
    private Boolean isBlocked;

    /** Przebieg w km. */
    @NotNull(message = "Przebieg jest wymagany")
    @PositiveOrZero(message = "Przebieg nie może być ujemny")
    private Double totalMileage;

    /** Baza pojazdu. */
    @NotBlank(message = "Baza pojazdu jest wymagana")
    private String currentBase;

    /** Typ pojazdu. */
    @NotNull(message = "Typ pojazdu jest wymagany")
    private VehicleType vehicleType;

    /** Planowany koniec ładowania. */
    private LocalDateTime chargingEndsAt;

    /** Numer rejestracyjny. */
    @NotBlank(message = "Numer rejestracyjny nie może być pusty")
    private String registrationNumber;

    /** Model. */
    @NotBlank(message = "Model pojazdu nie może być pusty")
    private String model;

    /** Pojemność baterii w kWh. */
    @NotNull(message = "Pojemność baterii jest wymagana")
    @Positive(message = "Pojemność baterii musi być większa od zera")
    private Double batteryCapacityKWh;

    /** Stan naładowania w %. */
    @NotNull(message = "Stan naładowania (SoC) jest wymagany")
    @Min(value = 0, message = "Stan naładowania nie może być mniejszy niż 0%")
    @Max(value = 100, message = "Stan naładowania nie może być większy niż 100%")
    private Integer stateOfCharge;

    /** Status pojazdu. */
    @NotNull(message = "Status pojazdu jest wymagany")
    private VehicleStatus status;
}
