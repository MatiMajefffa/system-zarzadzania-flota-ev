package com.evfleet.systemzarzadzaniaflotaev.dto;

import lombok.Getter;
import lombok.Setter;

/** Stacja pobrana z zewnętrznego źródła. */
@Getter
@Setter
public class ExternalStationDto {
    /** ID w źródle. */
    private String externalId;
    /** Nazwa stacji. */
    private String name;
    /** Moc w kW. */
    private Double powerKW;
    /** Czy stacja jest dostępna. */
    private Boolean isAvailable;
    /** Szerokość geograficzna. */
    private Double latitude;
    /** Długość geograficzna. */
    private Double longitude;
}