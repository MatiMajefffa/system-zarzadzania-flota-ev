package com.evfleet.systemzarzadzaniaflotaev.service;

import java.util.List;

/**
 * Oś czasu symulowanego przejazdu, budowana przy starcie trasy i uzupełniana o powrót po dojeździe.
 * Czasy są w sekundach symulacji liczonych od odbioru pojazdu (startedAt). Pozycja i poziom baterii
 * w dowolnej chwili wynikają z odczytu tej osi, więc symulacja jest deterministyczna.
 *
 * @param capacityKWh pojemność baterii pojazdu, do przeliczenia energii na procenty
 */
public record RouteTimeline(double capacityKWh, List<Segment> segments) {

    public enum Type { DRIVE, CHARGE, AT_DESTINATION, RETURN }

    /**
     * @param endSec       koniec odcinka; null dla pobytu w celu, który trwa do zgłoszenia dojazdu przez kierowcę
     * @param pathFromSec  początek odcinka na zapisanym przebiegu trasy (czas jazdy od początku przebiegu)
     * @param pathToSec    koniec odcinka na przebiegu; przy ładowaniu równy początkowi, bo pojazd stoi
     * @param distanceKm   dystans przejechany w odcinku
     * @param stationName  nazwa stacji dla odcinka ładowania
     */
    public record Segment(Type type, double startSec, Double endSec, double pathFromSec, double pathToSec,
                          double startEnergyKWh, double endEnergyKWh, double distanceKm, String stationName) {
    }
}
