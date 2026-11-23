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

    // WAIT: oczekiwanie na zajętą ładowarkę przed ładowaniem
    public enum Type { DRIVE, WAIT, CHARGE, AT_DESTINATION, RETURN }

    /**
     * @param endSec       koniec odcinka; null dla pobytu w celu, który trwa do zgłoszenia dojazdu przez kierowcę
     * @param pathFromSec  początek odcinka na zapisanym przebiegu trasy (czas jazdy bez utrudnień od początku przebiegu);
     *                     gdy odcinek trwa dłużej niż przejazd po przebiegu (korek), pojazd po prostu jedzie wolniej
     * @param pathToSec    koniec odcinka na przebiegu; przy postoju równy początkowi, bo pojazd stoi
     * @param distanceKm   dystans przejechany w odcinku
     * @param stationName  nazwa stacji dla oczekiwania i ładowania
     * @param note         opis losowego zdarzenia, np. "Korek: +8 min"; null, gdy nic się nie stało
     */
    public record Segment(Type type, double startSec, Double endSec, double pathFromSec, double pathToSec,
                          double startEnergyKWh, double endEnergyKWh, double distanceKm, String stationName, String note) {
    }
}
