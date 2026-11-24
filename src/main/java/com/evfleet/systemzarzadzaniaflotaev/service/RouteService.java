package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.RouteResponseDto;
import com.evfleet.systemzarzadzaniaflotaev.exception.RouteNotFeasibleException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Wyznacza trasy przez serwer OSRM. */
@Service
public class RouteService {

    /** Klient HTTP. */
    private final RestClient restClient = RestClient.create();
    /** Adres serwera OSRM. */
    private final String OSRM_URL = "http://localhost:5000";
    /** Maksymalna odległość punktu od drogi w metrach. */
    private static final double MAX_DISTANCE_FROM_ROAD_METERS = 2000;

    /**
     * Wyznacza trasę z punktu startowego do celu.
     *
     * @param startLon długość geograficzna startu
     * @param startLat szerokość geograficzna startu
     * @param endLon długość geograficzna celu
     * @param endLat szerokość geograficzna celu
     * @return trasa z OSRM
     */
    public RouteResponseDto.Route getRoute(double startLon, double startLat, double endLon, double endLat) {
        String url = String.format(Locale.US, "%s/route/v1/driving/%.6f,%.6f;%.6f,%.6f?geometries=geojson&overview=full",
                OSRM_URL, startLon, startLat, endLon, endLat);

        try {
            RouteResponseDto response = restClient.get()
                    .uri(url)
                    .header("Accept-Encoding", "identity") // Pobiera odpowiedź bez kompresji
                    .retrieve()
                    .body(RouteResponseDto.class);

            if (response != null && response.getRoutes() != null && !response.getRoutes().isEmpty()) {
                ensureInsideServiceArea(response);
                return response.getRoutes().get(0);
            }
            throw new RuntimeException("Nie udało się wyznaczyć trasy.");
        } catch (RouteNotFeasibleException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Błąd komunikacji z serwerem OSRM: " + e.getMessage(), e);
        }
    }

    /**
     * Sprawdza, czy punkty trasy leżą w obsługiwanym obszarze.
     *
     * @param response odpowiedź OSRM
     */
    private void ensureInsideServiceArea(RouteResponseDto response) {
        boolean outside = response.getWaypoints() != null && response.getWaypoints().stream()
                .anyMatch(waypoint -> waypoint.getDistance() != null && waypoint.getDistance() > MAX_DISTANCE_FROM_ROAD_METERS);
        if (outside) {
            throw new RouteNotFeasibleException("Trasa wychodzi poza obsługiwany obszar. System obsługuje tylko trasy w województwie śląskim.");
        }
    }

    /**
     * Wyznacza trasę przez podane punkty.
     *
     * @param points punkty trasy [długość, szerokość]
     * @return trasa z OSRM
     */
    public RouteResponseDto.Route getRouteThroughPoints(List<double[]> points) {
        return fetchRouteThroughPoints(points, "");
    }

    /**
     * Wyznacza trasę przez punkty z czasami fragmentów drogi.
     *
     * @param points punkty trasy [długość, szerokość]
     * @return trasa z czasami odcinków
     */
    public RouteResponseDto.Route getTimedRouteThroughPoints(List<double[]> points) {
        return fetchRouteThroughPoints(points, "&annotations=duration,distance");
    }

    /**
     * Pobiera trasę przez punkty z OSRM.
     *
     * @param points punkty trasy [długość, szerokość]
     * @param extraParams dodatkowe parametry zapytania
     * @return trasa z OSRM
     */
    private RouteResponseDto.Route fetchRouteThroughPoints(List<double[]> points, String extraParams) {
        String coordinates = points.stream()
                .map(point -> String.format(Locale.US, "%.6f,%.6f", point[0], point[1]))
                .collect(Collectors.joining(";"));
        String url = String.format("%s/route/v1/driving/%s?geometries=geojson&overview=full%s", OSRM_URL, coordinates, extraParams);

        try {
            RouteResponseDto response = restClient.get()
                    .uri(url)
                    .header("Accept-Encoding", "identity") // Pobiera odpowiedź bez kompresji
                    .retrieve()
                    .body(RouteResponseDto.class);

            if (response != null && response.getRoutes() != null && !response.getRoutes().isEmpty()) {
                ensureInsideServiceArea(response);
                return response.getRoutes().get(0);
            }
            throw new RuntimeException("Nie udało się wyznaczyć trasy z przystankiem.");
        } catch (RouteNotFeasibleException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Błąd komunikacji z serwerem OSRM (Waypoint): " + e.getMessage(), e);
        }
    }
}