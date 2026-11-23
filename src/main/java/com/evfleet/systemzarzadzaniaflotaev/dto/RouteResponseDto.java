package com.evfleet.systemzarzadzaniaflotaev.dto;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter
@Setter
public class RouteResponseDto {
    private List<Route> routes;
    private List<Waypoint> waypoints;

    @Getter
    @Setter
    public static class Waypoint {
        private Double distance; // Odległość punktu od drogi [m]
    }

    @Getter
    @Setter
    public static class Route {
        private Double distance; // Dystans [m]
        private Double duration; // Czas [s]
        private Geometry geometry;
        // Odcinki trasy
        private List<Leg> legs;
    }

    @Getter
    @Setter
    public static class Leg {
        private Double distance; // Dystans odcinka [m]
        private Double duration; // Czas odcinka [s]
        // Czasy i dystanse fragmentów odcinka
        private Annotation annotation;
    }

    @Getter
    @Setter
    public static class Annotation {
        private List<Double> duration;
        private List<Double> distance;
    }

    @Getter
    @Setter
    public static class Geometry {
        private String type;
        private List<List<Double>> coordinates; // Punkty trasy [długość, szerokość]
    }
}