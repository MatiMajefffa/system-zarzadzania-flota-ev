package com.evfleet.systemzarzadzaniaflotaev.dto;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

/** Odpowiedź OSRM z wyznaczoną trasą. */
@Getter
@Setter
public class RouteResponseDto {
    /** Wyznaczone trasy. */
    private List<Route> routes;
    /** Punkty trasy. */
    private List<Waypoint> waypoints;

    /** Punkt trasy. */
    @Getter
    @Setter
    public static class Waypoint {
        /** Odległość punktu od drogi [m]. */
        private Double distance;
    }

    /** Trasa OSRM. */
    @Getter
    @Setter
    public static class Route {
        /** Dystans [m]. */
        private Double distance;
        /** Czas [s]. */
        private Double duration;
        /** Geometria trasy. */
        private Geometry geometry;
        /** Odcinki trasy. */
        private List<Leg> legs;
    }

    /** Odcinek trasy. */
    @Getter
    @Setter
    public static class Leg {
        /** Dystans odcinka [m]. */
        private Double distance;
        /** Czas odcinka [s]. */
        private Double duration;
        /** Czasy i dystanse fragmentów odcinka. */
        private Annotation annotation;
    }

    /** Czas i dystans fragmentów odcinka. */
    @Getter
    @Setter
    public static class Annotation {
        /** Czasy fragmentów w sekundach. */
        private List<Double> duration;
        /** Dystanse fragmentów w metrach. */
        private List<Double> distance;
    }

    /** Geometria GeoJSON. */
    @Getter
    @Setter
    public static class Geometry {
        /** Typ geometrii. */
        private String type;
        /** Punkty trasy [długość, szerokość]. */
        private List<List<Double>> coordinates;
    }
}