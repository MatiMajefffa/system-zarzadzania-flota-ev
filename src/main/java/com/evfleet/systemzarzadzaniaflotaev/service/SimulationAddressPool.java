package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.BaseLocation;
import com.evfleet.systemzarzadzaniaflotaev.model.SimulationAddress;
import com.evfleet.systemzarzadzaniaflotaev.repository.BaseLocationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.SimulationAddressRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.evfleet.systemzarzadzaniaflotaev.service.GeoDistance.haversineKm;

/** Buduje pulę losowych adresów na Śląsku przez wyszukiwarkę adresów (Nominatim) i OSRM. */
@Slf4j
@Service
public class SimulationAddressPool {

    /** Obszar losowania punktów (prostokąt obejmujący województwo śląskie). */
    private static final double MIN_LAT = 49.39;
    private static final double MAX_LAT = 51.10;
    private static final double MIN_LON = 18.03;
    private static final double MAX_LON = 19.98;

    /** Przerwa między zapytaniami do Nominatim (limit 1 zapytanie na sekundę) [ms]. */
    private static final long REQUEST_INTERVAL_MS = 1100;
    /** Najwięcej prób na jeden adres w puli. */
    private static final int MAX_ATTEMPTS_PER_ADDRESS = 6;

    private final SimulationAddressRepository addressRepository;
    private final BaseLocationRepository baseRepository;
    private final RouteService routeService;
    private final RestClient restClient;
    private final String nominatimUrl;

    /**
     * Tworzy usługę puli adresów.
     *
     * @param addressRepository repozytorium adresów
     * @param baseRepository repozytorium baz
     * @param routeService usługa tras OSRM
     * @param nominatimUrl adres wyszukiwarki Nominatim
     */
    public SimulationAddressPool(SimulationAddressRepository addressRepository, BaseLocationRepository baseRepository,
                                 RouteService routeService,
                                 @Value("${application.simulation.nominatim-url}") String nominatimUrl) {
        this.addressRepository = addressRepository;
        this.baseRepository = baseRepository;
        this.routeService = routeService;
        this.nominatimUrl = nominatimUrl;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(requestFactory)
                .defaultHeader("User-Agent", "ev-fleet-management-simulation/1.0")
                .build();
    }

    /**
     * Uzupełnia pulę do podanej liczby adresów i zwraca wszystkie adresy.
     *
     * @param size docelowa liczba adresów
     * @param onProgress wywoływane z liczbą adresów w puli
     * @return adresy z puli
     */
    public List<SimulationAddress> ensurePool(int size, IntConsumer onProgress) {
        long count = addressRepository.count();
        List<BaseLocation> bases = baseRepository.findAll();
        Random random = new Random();
        int attempts = 0;
        int maxAttempts = (int) (size - count) * MAX_ATTEMPTS_PER_ADDRESS;

        while (count < size && attempts < maxAttempts) {
            attempts++;
            double lat = MIN_LAT + random.nextDouble() * (MAX_LAT - MIN_LAT);
            double lon = MIN_LON + random.nextDouble() * (MAX_LON - MIN_LON);
            SimulationAddress address = reverseGeocode(lat, lon);
            pause();
            if (address == null || addressRepository.existsByLabel(address.getLabel()) || !isRoutable(address, bases)) {
                continue;
            }
            addressRepository.save(address);
            count++;
            onProgress.accept((int) count);
        }
        if (count < size) {
            log.warn("Pula adresów ma {} z {} adresów", count, size);
        }
        return addressRepository.findAll();
    }

    /**
     * Zamienia punkt na adres przez Nominatim; zwraca null poza Śląskiem albo bez ulicy.
     *
     * @param lat szerokość geograficzna
     * @param lon długość geograficzna
     * @return adres albo null
     */
    @SuppressWarnings("unchecked")
    private SimulationAddress reverseGeocode(double lat, double lon) {
        String url = String.format(Locale.US, "%s/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1&accept-language=pl",
                nominatimUrl, lat, lon);
        try {
            Map<String, Object> result = restClient.get().uri(url).retrieve().body(Map.class);
            if (result == null || result.get("address") == null || result.get("lat") == null) {
                return null;
            }
            Map<String, Object> address = (Map<String, Object>) result.get("address");
            String state = String.valueOf(address.getOrDefault("state", ""));
            Object road = address.get("road");
            Object place = Stream.of("city", "town", "village", "suburb", "hamlet")
                    .map(address::get).filter(value -> value != null).findFirst().orElse(null);
            if (!state.toLowerCase(Locale.forLanguageTag("pl")).contains("śląskie") || road == null || place == null) {
                return null;
            }
            String street = address.get("house_number") != null ? road + " " + address.get("house_number") : road.toString();
            return new SimulationAddress(street + ", " + place, Double.parseDouble(result.get("lat").toString()),
                    Double.parseDouble(result.get("lon").toString()));
        } catch (Exception e) {
            log.warn("Nominatim: nie udało się odczytać adresu dla {}, {}: {}", lat, lon, e.getMessage());
            return null;
        }
    }

    /**
     * Sprawdza w OSRM, czy do adresu da się dojechać z najbliższej bazy.
     *
     * @param address adres
     * @param bases bazy floty
     * @return true, jeśli trasa istnieje w obsługiwanym obszarze
     */
    private boolean isRoutable(SimulationAddress address, List<BaseLocation> bases) {
        BaseLocation nearest = bases.stream()
                .min(Comparator.comparingDouble(base -> haversineKm(base.getLongitude(), base.getLatitude(),
                        address.getLongitude(), address.getLatitude())))
                .orElse(null);
        if (nearest == null) {
            return false;
        }
        try {
            routeService.getRoute(nearest.getLongitude(), nearest.getLatitude(), address.getLongitude(), address.getLatitude());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Czeka przed kolejnym zapytaniem do Nominatim.
     */
    private static void pause() {
        try {
            Thread.sleep(REQUEST_INTERVAL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Przerwano budowanie puli adresów", e);
        }
    }

    /**
     * Zwraca opis puli adresów do logów.
     *
     * @param addresses adresy
     * @return liczba adresów według miejscowości
     */
    public static String describe(List<SimulationAddress> addresses) {
        return addresses.stream().collect(Collectors.groupingBy(a -> a.getLabel().substring(a.getLabel().lastIndexOf(", ") + 2),
                Collectors.counting())).size() + " miejscowości";
    }
}
