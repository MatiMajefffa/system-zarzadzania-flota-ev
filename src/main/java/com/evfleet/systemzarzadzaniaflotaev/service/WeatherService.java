package com.evfleet.systemzarzadzaniaflotaev.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Locale;

/** Pobieranie temperatury z Open-Meteo. */
@Service
@Slf4j
public class WeatherService {

    /** Temperatura przyjmowana bez danych pogodowych. */
    private static final double FALLBACK_TEMPERATURE_C = 15.0;

    /** Klient HTTP. */
    private final RestClient restClient;
    /** Adres API pogody. */
    private final String weatherUrl;

    /**
     * Tworzy klienta serwisu pogodowego.
     *
     * @param weatherUrl adres API pogody
     */
    public WeatherService(@Value("${application.weather.url}") String weatherUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.weatherUrl = weatherUrl;
    }

    /**
     * Zwraca aktualną temperaturę w punkcie.
     *
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @return temperatura w °C albo wartość domyślna
     */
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

    /**
     * Odpowiedź serwisu Open-Meteo.
     *
     * @param current bieżąca pogoda
     */
    private record OpenMeteoResponse(Current current) {
    }

    /**
     * Aktualna temperatura z Open-Meteo.
     *
     * @param temperature_2m temperatura 2 m nad ziemią w °C
     */
    private record Current(Double temperature_2m) {
    }
}
