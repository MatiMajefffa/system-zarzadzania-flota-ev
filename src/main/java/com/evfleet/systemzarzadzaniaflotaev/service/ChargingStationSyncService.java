package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.StationSyncResultDto;
import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import com.evfleet.systemzarzadzaniaflotaev.model.ExternalSyncState;
import com.evfleet.systemzarzadzaniaflotaev.model.StationStatus;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingStationRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.ExternalSyncStateRepository;
import com.evfleet.systemzarzadzaniaflotaev.service.EipaClient.Dataset;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.evfleet.systemzarzadzaniaflotaev.service.GeoDistance.haversineKm;

/**
 * Synchronizuje stacje ładowania. Główne źródło to EIPA (UDT): dane statyczne pobierane na żądanie
 * i status punktów odświeżany cyklicznie. OpenChargeMap służy jako zapas, gdy EIPA nie odpowiada.
 */
@Service
public class ChargingStationSyncService {

    private static final Logger log = LoggerFactory.getLogger(ChargingStationSyncService.class);
    private static final double DEFAULT_POWER_KW = 22.0;

    // Ceny spoza tego zakresu (zł/kWh) traktujemy jako błędne wpisy operatorów
    private static final double MIN_VALID_PRICE = 0.3;
    private static final double MAX_VALID_PRICE = 10.0;

    // Dane punktu z pliku dynamic.json; hasStatus = false, gdy operator nie podaje statusu
    private record PointState(boolean hasStatus, boolean operational, boolean free, List<Double> pricesPerKWh) {
    }

    // Lokalizacja z EIPA (baza) z zebranymi punktami ładowania jej stacji elektrycznych
    private static final class PoolAggregate {
        final JsonNode pool;
        final Set<Long> pointIds = new HashSet<>();
        double maxPowerKw;

        PoolAggregate(JsonNode pool) {
            this.pool = pool;
        }
    }

    private final ChargingStationRepository stationRepository;
    private final ExternalSyncStateRepository syncStateRepository;
    private final EipaClient eipaClient;
    private final TransactionTemplate transactionTemplate;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    private final double centerLat;
    private final double centerLng;
    private final double radiusKm;
    // Minimalny odstęp między pobraniami plików statycznych (limit UDT: 10 pobrań na godzinę, jedna synchronizacja to 3 pliki)
    private final Duration staticMinInterval;
    // Co ile dane statyczne uznajemy za nieaktualne i pobieramy automatycznie
    private final Duration staticRefreshInterval;
    private final String ocmApiKey;

    public ChargingStationSyncService(ChargingStationRepository stationRepository,
                                      ExternalSyncStateRepository syncStateRepository,
                                      EipaClient eipaClient,
                                      TransactionTemplate transactionTemplate,
                                      @Value("${application.stations.center-lat}") double centerLat,
                                      @Value("${application.stations.center-lng}") double centerLng,
                                      @Value("${application.stations.radius-km}") double radiusKm,
                                      @Value("${application.eipa.static-min-interval-minutes}") long staticMinIntervalMinutes,
                                      @Value("${application.eipa.static-refresh-hours}") long staticRefreshHours,
                                      @Value("${application.ocm.api-key:}") String ocmApiKey) {
        this.stationRepository = stationRepository;
        this.syncStateRepository = syncStateRepository;
        this.eipaClient = eipaClient;
        this.transactionTemplate = transactionTemplate;
        this.centerLat = centerLat;
        this.centerLng = centerLng;
        this.radiusKm = radiusKm;
        this.staticMinInterval = Duration.ofMinutes(staticMinIntervalMinutes);
        this.staticRefreshInterval = Duration.ofHours(staticRefreshHours);
        this.ocmApiKey = ocmApiKey == null ? "" : ocmApiKey.trim();
    }

    // Automatycznie pobiera listę stacji, gdy jej nie ma albo jest starsza niż static-refresh-hours.
    // Pierwsze sprawdzenie chwilę po starcie aplikacji, potem cyklicznie.
    @Scheduled(initialDelayString = "${application.eipa.static-check-initial-delay-ms}",
            fixedDelayString = "${application.eipa.static-check-ms}")
    public void refreshStaticDataIfStale() {
        if (!eipaClient.isConfigured()) {
            return;
        }
        ExternalSyncState state = staticSyncState();
        LocalDateTime now = LocalDateTime.now();
        boolean haveEipaData = stationRepository.existsByExternalIdStartingWith(ChargingStation.EIPA_PREFIX);
        boolean fresh = state.getLastSuccessAt() != null
                && state.getLastSuccessAt().plus(staticRefreshInterval).isAfter(now);
        if ((haveEipaData && fresh) || tooSoonForStaticDownload(state, now)) {
            return;
        }
        try {
            StationSyncResultDto result = syncStations();
            log.info("Automatyczna synchronizacja stacji: {}", result.message());
        } catch (Exception e) {
            log.warn("Automatyczna synchronizacja stacji nie powiodła się: {}", e.getMessage());
        }
    }

    public synchronized StationSyncResultDto syncStations() {
        if (eipaClient.isConfigured()) {
            try {
                return syncFromEipa();
            } catch (ResponseStatusException e) {
                throw e;
            } catch (Exception e) {
                log.warn("Synchronizacja z EIPA nie powiodła się: {}", e.getMessage());
                // Nie nadpisujemy danych EIPA uboższymi danymi z OCM, tylko zostawiamy poprzednie
                if (stationRepository.existsByExternalIdStartingWith(ChargingStation.EIPA_PREFIX)) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                            "EIPA nie odpowiada, pozostawiono wcześniej pobrane stacje z EIPA");
                }
            }
        }
        if (ocmApiKey.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Brak dostępu do EIPA i brak klucza OpenChargeMap");
        }
        return syncFromOpenChargeMap();
    }

    // Odświeża tylko statusy już zapisanych stacji EIPA, bez pobierania danych statycznych
    @Scheduled(initialDelayString = "${application.eipa.status-refresh-ms}",
            fixedDelayString = "${application.eipa.status-refresh-ms}")
    public synchronized void refreshEipaStatuses() {
        if (!eipaClient.isConfigured() || !stationRepository.existsByExternalIdStartingWith(ChargingStation.EIPA_PREFIX)) {
            return;
        }
        try {
            Map<Long, PointState> states = fetchPointStates();
            transactionTemplate.executeWithoutResult(tx -> {
                LocalDateTime now = LocalDateTime.now();
                for (ChargingStation station : stationRepository.findEipaStationsWithPoints()) {
                    applyEipaStatus(station, states, now);
                }
            });
        } catch (Exception e) {
            log.warn("Nie udało się odświeżyć statusów stacji z EIPA: {}", e.getMessage());
        }
    }

    private StationSyncResultDto syncFromEipa() {
        ExternalSyncState state = staticSyncState();
        LocalDateTime now = LocalDateTime.now();
        if (tooSoonForStaticDownload(state, now)) {
            long minutesLeft = Duration.between(now, state.getLastAttemptAt().plus(staticMinInterval)).toMinutes() + 1;
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Limit pobrań EIPA: kolejna synchronizacja możliwa za ok. " + minutesLeft + " min");
        }
        // Zapis próby przed pobraniem: nieudane pobranie też zużywa limit
        state.setLastAttemptAt(now);
        syncStateRepository.save(state);

        try {
            StationSyncResultDto result = downloadEipaStations();
            state.setLastSuccessAt(LocalDateTime.now());
            state.setLastMessage(result.message());
            syncStateRepository.save(state);
            return result;
        } catch (RuntimeException e) {
            state.setLastMessage("Błąd: " + e.getMessage());
            syncStateRepository.save(state);
            throw e;
        }
    }

    private ExternalSyncState staticSyncState() {
        return syncStateRepository.findById(ExternalSyncState.EIPA_STATIC).orElseGet(() -> {
            ExternalSyncState state = new ExternalSyncState();
            state.setName(ExternalSyncState.EIPA_STATIC);
            return state;
        });
    }

    private boolean tooSoonForStaticDownload(ExternalSyncState state, LocalDateTime now) {
        return state.getLastAttemptAt() != null && state.getLastAttemptAt().plus(staticMinInterval).isAfter(now);
    }

    private StationSyncResultDto downloadEipaStations() {
        Map<Long, PoolAggregate> pools = new HashMap<>();
        for (JsonNode pool : eipaClient.fetch(Dataset.POOL)) {
            if (!pool.path("charging").asBoolean(false) || !hasCoordinates(pool)) continue;
            double lat = pool.path("latitude").asDouble();
            double lng = pool.path("longitude").asDouble();
            if (haversineKm(centerLng, centerLat, lng, lat) > radiusKm) continue;
            pools.put(pool.path("id").asLong(), new PoolAggregate(pool));
        }

        // Stacja elektryczna -> baza; stacje zawieszone przez operatora pomijamy
        Map<Long, PoolAggregate> poolByStation = new HashMap<>();
        for (JsonNode station : eipaClient.fetch(Dataset.STATION)) {
            if (!"E".equals(station.path("type").asText()) || station.path("suspended").asBoolean(false)) continue;
            PoolAggregate pool = pools.get(station.path("pool_id").asLong());
            if (pool != null) {
                poolByStation.put(station.path("id").asLong(), pool);
            }
        }

        for (JsonNode point : eipaClient.fetch(Dataset.POINT)) {
            PoolAggregate pool = poolByStation.get(point.path("station_id").asLong());
            if (pool == null) continue;
            pool.pointIds.add(point.path("id").asLong());
            pool.maxPowerKw = Math.max(pool.maxPowerKw, maxPower(point));
        }

        Map<Long, PointState> states = fetchPointStates();
        LocalDateTime updatedAt = LocalDateTime.now();

        List<ChargingStation> stations = new ArrayList<>();
        for (Map.Entry<Long, PoolAggregate> entry : pools.entrySet()) {
            PoolAggregate aggregate = entry.getValue();
            if (aggregate.pointIds.isEmpty()) continue;

            ChargingStation station = new ChargingStation();
            station.setExternalId(ChargingStation.EIPA_PREFIX + entry.getKey());
            station.setName(displayName(aggregate.pool));
            station.setPowerKW(aggregate.maxPowerKw > 0 ? aggregate.maxPowerKw : DEFAULT_POWER_KW);
            station.setLocation(point(aggregate.pool.path("latitude").asDouble(), aggregate.pool.path("longitude").asDouble()));
            station.setEipaPointIds(aggregate.pointIds);
            applyEipaStatus(station, states, updatedAt);
            stations.add(station);
        }

        if (stations.isEmpty()) {
            throw new IllegalStateException("EIPA nie zwróciło żadnych stacji w zadanym obszarze");
        }
        replaceAllStations(stations);
        return new StationSyncResultDto("EIPA", stations.size(),
                "Pobrano " + stations.size() + " lokalizacji ładowania z EIPA");
    }

    private Map<Long, PointState> fetchPointStates() {
        Map<Long, PointState> states = new HashMap<>();
        for (JsonNode item : eipaClient.fetch(Dataset.DYNAMIC)) {
            List<Double> prices = new ArrayList<>();
            for (JsonNode price : item.path("prices")) {
                if (!"kWh".equals(price.path("unit").asText())) continue;
                double value = price.path("price").asDouble(0);
                if (value >= MIN_VALID_PRICE && value <= MAX_VALID_PRICE) {
                    prices.add(value);
                }
            }

            JsonNode status = item.path("status");
            boolean hasStatus = status.isObject();
            boolean operational = hasStatus && status.path("availability").asInt(0) == 1;
            boolean free = operational && status.path("status").asInt(0) == 1;
            if (hasStatus || !prices.isEmpty()) {
                states.put(item.path("point_id").asLong(), new PointState(hasStatus, operational, free, prices));
            }
        }
        return states;
    }

    private void applyEipaStatus(ChargingStation station, Map<Long, PointState> states, LocalDateTime updatedAt) {
        int total = station.getEipaPointIds().size();
        int free = 0;
        int operational = 0;
        int withData = 0;
        List<Double> prices = new ArrayList<>();
        for (Long pointId : station.getEipaPointIds()) {
            PointState state = states.get(pointId);
            if (state == null) continue;
            prices.addAll(state.pricesPerKWh());
            if (!state.hasStatus()) continue;
            withData++;
            if (state.operational()) operational++;
            if (state.free()) free++;
        }
        station.setPricePerKWh(median(prices));

        StationStatus status;
        if (free > 0) status = StationStatus.WOLNA;
        else if (operational > 0) status = StationStatus.ZAJETA;
        else if (withData > 0) status = StationStatus.NIEDOSTEPNA;
        else status = StationStatus.BRAK_DANYCH;

        station.applyStatus(status, withData > 0 ? free : null, total, updatedAt);
    }

    // Punkty mają po kilka taryf, więc za cenę stacji przyjmujemy medianę
    private static Double median(List<Double> values) {
        if (values.isEmpty()) return null;
        List<Double> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }

    // Moc punktu: największa z deklarowanych trybów ładowania i złączy
    private static double maxPower(JsonNode point) {
        double max = 0;
        for (String field : List.of("charging_solutions", "connectors")) {
            for (JsonNode item : point.path(field)) {
                max = Math.max(max, item.path("power").asDouble(0));
            }
        }
        return max;
    }

    private static String displayName(JsonNode pool) {
        String name = pool.path("name").asText("").trim();
        String city = pool.path("city").asText("").trim();
        if (name.isEmpty()) {
            return city.isEmpty() ? "Stacja ładowania EV" : "Stacja ładowania, " + city;
        }
        return city.isEmpty() || name.toLowerCase().contains(city.toLowerCase()) ? name : name + ", " + city;
    }

    private static boolean hasCoordinates(JsonNode node) {
        return node.path("latitude").isNumber() && node.path("longitude").isNumber();
    }

    private StationSyncResultDto syncFromOpenChargeMap() {
        String url = "https://api.openchargemap.io/v3/poi/?" +
                "output=json" +
                "&countrycode=PL" +
                "&latitude=" + centerLat +
                "&longitude=" + centerLng +
                "&distance=" + radiusKm +
                "&distanceunit=KM" +
                "&maxresults=250" +
                "&compact=true" +
                "&verbose=false" +
                "&key=" + ocmApiKey;

        JsonNode rootArray;
        try {
            String jsonResponse = restTemplate.getForObject(url, String.class);
            rootArray = objectMapper.readTree(jsonResponse == null ? "[]" : jsonResponse);
        } catch (Exception e) {
            log.warn("Synchronizacja z OpenChargeMap nie powiodła się: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Ani EIPA, ani OpenChargeMap nie odpowiada");
        }

        List<ChargingStation> stations = new ArrayList<>();
        for (JsonNode item : rootArray) {
            JsonNode addressInfo = item.path("AddressInfo");
            double lat = addressInfo.path("Latitude").asDouble(0.0);
            double lng = addressInfo.path("Longitude").asDouble(0.0);
            if (lat == 0.0 || lng == 0.0) continue;

            double powerKw = DEFAULT_POWER_KW;
            JsonNode connections = item.path("Connections");
            if (connections.isArray() && !connections.isEmpty()) {
                double kw = connections.get(0).path("PowerKW").asDouble(0.0);
                if (kw > 0) {
                    powerKw = kw;
                }
            }

            ChargingStation station = new ChargingStation();
            station.setExternalId(ChargingStation.OCM_PREFIX + item.path("ID").asText());
            station.setName(addressInfo.path("Title").asText("Stacja Ładowania EV"));
            station.setPowerKW(powerKw);
            station.setLocation(point(lat, lng));
            // OCM nie podaje bieżącego statusu punktów
            station.applyStatus(StationStatus.BRAK_DANYCH, null, null, null);
            stations.add(station);
        }

        replaceAllStations(stations);
        return new StationSyncResultDto("OCM", stations.size(),
                "EIPA niedostępne, pobrano " + stations.size() + " stacji z OpenChargeMap (bez statusu)");
    }

    private void replaceAllStations(List<ChargingStation> stations) {
        transactionTemplate.executeWithoutResult(tx -> {
            // deleteAll usuwa też powiązane punkty z tabeli charging_station_points
            stationRepository.deleteAll();
            stationRepository.flush();
            stationRepository.saveAll(stations);
        });
    }

    // Geometria PostGIS (SRID 4326: X=Longitude, Y=Latitude)
    private org.locationtech.jts.geom.Point point(double lat, double lng) {
        return geometryFactory.createPoint(new Coordinate(lng, lat));
    }
}
