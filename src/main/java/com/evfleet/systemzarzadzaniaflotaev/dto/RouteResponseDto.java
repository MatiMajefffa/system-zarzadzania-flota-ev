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
        private Double distance; // Odległość punktu od najbliższej drogi na mapie w metrach
    }

    @Getter
    @Setter
    public static class Route {
        private Double distance; // Dystans w metrach
        private Double duration; // Czas w sekundach
        private Geometry geometry;
        // Odcinki między kolejnymi punktami trasy (start, postoje, cel)
        private List<Leg> legs;
    }

    @Getter
    @Setter
    public static class Leg {
        private Double distance; // Dystans odcinka w metrach
        private Double duration; // Czas odcinka w sekundach
        // Czasy i dystanse między kolejnymi punktami geometrii; tylko przy zapytaniu z annotations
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
        private List<List<Double>> coordinates; // Współrzędne trasy [longitude, latitude]
    }
}