package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Rozliczenie zakończonej trasy: dystans, energia, czas i koszty. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class RouteSettlement {

    /** Przejechany dystans tam i z powrotem [km]. */
    @Column(name = "settled_distance_km")
    private Double distanceKm;

    /** Zużyta energia [kWh]. */
    @Column(name = "settled_energy_kwh")
    private Double energyKWh;

    /** Energia doładowana na stacjach publicznych [kWh]. */
    @Column(name = "settled_public_kwh")
    private Double publicKWh;

    /** Energia do uzupełnienia w bazie [kWh]. */
    @Column(name = "settled_depot_kwh")
    private Double depotKWh;

    /** Koszt ładowania na stacjach publicznych [zł]. */
    @Column(name = "settled_public_cost_pln")
    private Double publicChargingCostPln;

    /** Koszt energii z bazy [zł]. */
    @Column(name = "settled_depot_cost_pln")
    private Double depotEnergyCostPln;

    /** Czas pracy kierowcy w czasie symulacji [min]. */
    @Column(name = "settled_work_minutes")
    private Double workMinutes;

    /** Czas jazdy w czasie symulacji [min]. */
    @Column(name = "settled_driving_minutes")
    private Double drivingMinutes;

    /** Czas ładowania i oczekiwania na ładowarkę [min]. */
    @Column(name = "settled_charging_minutes")
    private Double chargingMinutes;

    /** Koszt pracy kierowcy [zł]. */
    @Column(name = "settled_driver_cost_pln")
    private Double driverCostPln;

    /** Koszt całkowity [zł]. */
    @Column(name = "settled_total_cost_pln")
    private Double totalCostPln;
}
