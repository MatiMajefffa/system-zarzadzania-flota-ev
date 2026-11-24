package com.evfleet.systemzarzadzaniaflotaev.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Stacja ładowania wysyłana do frontendu. */
@Getter
@Setter
public class ChargingStationDto {
    /** ID stacji. */
    private Long id;

    /** Nazwa stacji. */
    @NotBlank(message = "Nazwa stacji jest wymagana")
    private String name;

    /** Moc w kW. */
    @NotNull(message = "Moc ładowarki jest wymagana")
    @Positive(message = "Moc ładowarki musi być większa od zera")
    private Double powerKW;

    /** Czy stacja jest dostępna. */
    private Boolean isAvailable;

    /** Status stacji. */
    private String status;

    /** Liczba wolnych punktów. */
    private Integer freePoints;

    /** Liczba wszystkich punktów. */
    private Integer totalPoints;

    /** Czas ostatniej zmiany statusu. */
    private LocalDateTime statusUpdatedAt;

    /** Cena za kWh w zł. */
    private Double pricePerKWh;

    /** Źródło danych stacji. */
    private String source;

    /** Szerokość geograficzna. */
    @NotNull(message = "Szerokość geograficzna jest wymagana")
    private Double latitude;

    /** Długość geograficzna. */
    @NotNull(message = "Długość geograficzna jest wymagana")
    private Double longitude;
}