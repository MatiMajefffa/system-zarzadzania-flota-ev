package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Koszt trasy zapisany przy zleceniu [zł]
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class PlannedRouteCost {

    @Column(name = "planned_cost_pln")
    private Double totalPln;

    @Column(name = "planned_depot_energy_cost_pln")
    private Double depotEnergyCostPln;

    @Column(name = "planned_public_charging_cost_pln")
    private Double publicChargingCostPln;

    @Column(name = "planned_time_cost_pln")
    private Double timeCostPln;

    @Column(name = "planned_low_soc_penalty_pln")
    private Double lowSocPenaltyPln;

    // Energia z bazy i ze stacji po drodze [kWh]
    @Column(name = "planned_depot_kwh")
    private Double depotKWh;

    @Column(name = "planned_public_kwh")
    private Double publicKWh;

    @Column(name = "planned_final_soc_percent")
    private Double finalSocPercent;
}
