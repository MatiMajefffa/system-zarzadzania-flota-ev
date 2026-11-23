package com.evfleet.systemzarzadzaniaflotaev.service;

import java.util.List;

// Oś czasu symulowanego przejazdu
public record RouteTimeline(double capacityKWh, List<Segment> segments) {

    // Rodzaje odcinków osi czasu
    public enum Type { DRIVE, WAIT, CHARGE, AT_DESTINATION, RETURN }

    // Odcinek osi czasu
    public record Segment(Type type, double startSec, Double endSec, double pathFromSec, double pathToSec,
                          double startEnergyKWh, double endEnergyKWh, double distanceKm, String stationName, String note) {
    }
}
