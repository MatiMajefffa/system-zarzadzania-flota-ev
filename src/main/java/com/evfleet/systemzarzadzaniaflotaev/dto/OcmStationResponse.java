package com.evfleet.systemzarzadzaniaflotaev.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/** Stacja z odpowiedzi OpenChargeMap. */
@Getter
@Setter
public class OcmStationResponse {

    /** Adres stacji. */
    @JsonProperty("AddressInfo")
    private AddressInfo addressInfo;

    /** Adres stacji z OpenChargeMap. */
    @Getter
    @Setter
    public static class AddressInfo {
        /** Nazwa. */
        private String Title;
        /** Szerokość geograficzna. */
        private Double Latitude;
        /** Długość geograficzna. */
        private Double Longitude;
        /** Ulica i numer. */
        private String AddressLine1;
    }
}