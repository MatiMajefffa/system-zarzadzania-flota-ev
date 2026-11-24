package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Koszt trasy zapisany przy zleceniu [zł]. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class PlannedRouteCost {

    /** Koszt całkowity w zł. */
    @Column(name = "planned_cost_pln")
    private Double totalPln;

    /** Koszt energii z bazy w zł. */
    @Column(name = "planned_depot_energy_cost_pln")
    private Double depotEnergyCostPln;

    /** Koszt ładowania na stacjach publicznych w zł. */
    @Column(name = "planned_public_charging_cost_pln")
    private Double publicChargingCostPln;

    /** Koszt czasu kierowcy w zł. */
    @Column(name = "planned_time_cost_pln")
    private Double timeCostPln;

    /** Kara za niski stan baterii w zł. */
    @Column(name = "planned_low_soc_penalty_pln")
    private Double lowSocPenaltyPln;

    /** Energia z bazy i ze stacji po drodze [kWh]. */
    @Column(name = "planned_depot_kwh")
    private Double depotKWh;

    /** Energia z publicznych stacji w kWh. */
    @Column(name = "planned_public_kwh")
    private Double publicKWh;

    /** Stan baterii po powrocie w %. */
    @Column(name = "planned_final_soc_percent")
    private Double finalSocPercent;
}
