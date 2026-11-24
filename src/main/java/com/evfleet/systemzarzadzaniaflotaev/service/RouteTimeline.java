package com.evfleet.systemzarzadzaniaflotaev.service;

import java.util.List;

/**
 * Oś czasu symulowanego przejazdu.
 *
 * @param capacityKWh pojemność baterii w kWh
 * @param segments odcinki osi czasu
 */
public record RouteTimeline(double capacityKWh, List<Segment> segments) {

    /** Rodzaje odcinków osi czasu. */
    public enum Type {
        /** Jazda do celu. */
        DRIVE,
        /** Czekanie na zajętą ładowarkę. */
        WAIT,
        /** Ładowanie na stacji. */
        CHARGE,
        /** Postój w miejscu docelowym. */
        AT_DESTINATION,
        /** Powrót do bazy. */
        RETURN
    }

    /**
     * Odcinek osi czasu.
     *
     * @param type rodzaj odcinka
     * @param startSec początek w sekundach symulacji
     * @param endSec koniec w sekundach albo null, gdy odcinek trwa
     * @param pathFromSec początek fragmentu przebiegu trasy w sekundach jazdy
     * @param pathToSec koniec fragmentu przebiegu trasy w sekundach jazdy
     * @param startEnergyKWh energia na początku w kWh
     * @param endEnergyKWh energia na końcu w kWh
     * @param distanceKm dystans w km
     * @param stationName nazwa stacji
     * @param note opis zdarzenia
     */
    public record Segment(Type type, double startSec, Double endSec, double pathFromSec, double pathToSec,
                          double startEnergyKWh, double endEnergyKWh, double distanceKm, String stationName, String note) {
    }
}
