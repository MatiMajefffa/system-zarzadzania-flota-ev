package com.evfleet.systemzarzadzaniaflotaev.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
@Slf4j
public class WeatherService {

    // Temperatura przyjmowana bez danych pogodowych
    private static final double FALLBACK_TEMPERATURE_C = 15.0;

    private final RestClient restClient;
    private final String weatherUrl;
    private final String archiveUrl;

    // Tworzy klienta serwisu pogodowego
    public WeatherService(@Value("${application.weather.url}") String weatherUrl,
                          @Value("${application.weather.archive-url}") String archiveUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.weatherUrl = weatherUrl;
        this.archiveUrl = archiveUrl;
    }

    /**
     * Zwraca średnie dzienne temperatury z archiwum pogody (brakujące dni z prognozy, potem wartość domyślna).
     *
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @param from pierwszy dzień
     * @param to ostatni dzień
     * @return temperatura dla każdego dnia okresu [°C]
     */
    public Map<LocalDate, Double> getDailyTemperatures(double latitude, double longitude, LocalDate from, LocalDate to) {
        Map<LocalDate, Double> temperatures = new HashMap<>();
        fetchDaily(archiveUrl + "/v1/archive", latitude, longitude, from, to, temperatures);
        // Ostatnie dni nie trafiły jeszcze do archiwum
        LocalDate recentFrom = from.isBefore(LocalDate.now().minusDays(90)) ? LocalDate.now().minusDays(90) : from;
        if (from.datesUntil(to.plusDays(1)).anyMatch(day -> !temperatures.containsKey(day)) && !recentFrom.isAfter(to)) {
            fetchDaily(weatherUrl + "/v1/forecast", latitude, longitude, recentFrom, to, temperatures);
        }
        long missing = from.datesUntil(to.plusDays(1)).filter(day -> !temperatures.containsKey(day)).count();
        if (missing > 0) {
            log.warn("Brak temperatury dla {} dni, przyjęto {}°C", missing, FALLBACK_TEMPERATURE_C);
        }
        from.datesUntil(to.plusDays(1)).forEach(day -> temperatures.putIfAbsent(day, FALLBACK_TEMPERATURE_C));
        return temperatures;
    }

    /**
     * Pobiera średnie dzienne temperatury i dopisuje brakujące dni do mapy.
     *
     * @param endpoint adres usługi Open-Meteo
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @param from pierwszy dzień
     * @param to ostatni dzień
     * @param temperatures mapa uzupełniana temperaturami
     */
    private void fetchDaily(String endpoint, double latitude, double longitude, LocalDate from, LocalDate to,
                            Map<LocalDate, Double> temperatures) {
        String url = String.format(Locale.US,
                "%s?latitude=%.4f&longitude=%.4f&start_date=%s&end_date=%s&daily=temperature_2m_mean&timezone=Europe%%2FWarsaw",
                endpoint, latitude, longitude, from, to);
        try {
            DailyResponse response = restClient.get().uri(url).retrieve().body(DailyResponse.class);
            if (response == null || response.daily() == null || response.daily().time() == null) {
                return;
            }
            List<String> days = response.daily().time();
            List<Double> values = response.daily().temperature_2m_mean();
            for (int i = 0; i < days.size() && values != null && i < values.size(); i++) {
                if (values.get(i) != null) {
                    temperatures.putIfAbsent(LocalDate.parse(days.get(i)), values.get(i));
                }
            }
        } catch (Exception e) {
            log.warn("Nie udało się pobrać temperatur dziennych z {}: {}", endpoint, e.getMessage());
        }
    }

    // Zwraca aktualną temperaturę w punkcie
    public double getCurrentTemperature(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return FALLBACK_TEMPERATURE_C;
        }

        String url = String.format(Locale.US, "%s/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m",
                weatherUrl, latitude, longitude);
        try {
            OpenMeteoResponse response = restClient.get().uri(url).retrieve().body(OpenMeteoResponse.class);
            if (response != null && response.current() != null && response.current().temperature_2m() != null) {
                return response.current().temperature_2m();
            }
            log.warn("Serwis pogodowy nie zwrócił temperatury, przyjęto {}°C", FALLBACK_TEMPERATURE_C);
        } catch (Exception e) {
            log.warn("Nie udało się pobrać temperatury, przyjęto {}°C: {}", FALLBACK_TEMPERATURE_C, e.getMessage());
        }
        return FALLBACK_TEMPERATURE_C;
    }

    // Odpowiedź serwisu Open-Meteo
    private record OpenMeteoResponse(Current current) {
    }

    /**
     * Odpowiedź Open-Meteo z danymi dziennymi.
     *
     * @param daily dane dzienne
     */
    private record DailyResponse(Daily daily) {
    }

    /**
     * Daty i średnie dzienne temperatury.
     *
     * @param time daty
     * @param temperature_2m_mean średnie temperatury [°C]
     */
    private record Daily(List<String> time, List<Double> temperature_2m_mean) {
    }

    // Aktualna temperatura z Open-Meteo
    private record Current(Double temperature_2m) {
    }
}
