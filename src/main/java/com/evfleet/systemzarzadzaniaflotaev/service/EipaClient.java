package com.evfleet.systemzarzadzaniaflotaev.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;

/**
 * Pobiera pliki JSON z Ewidencji Infrastruktury Paliw Alternatywnych (UDT).
 * Dokumentacja formatu: https://eipa.udt.gov.pl/reader/docs
 * Limity UDT: pliki statyczne 10 pobrań na godzinę, plik dynamiczny 240 pobrań na godzinę.
 */
@Component
public class EipaClient {

    public enum Dataset {
        POOL("pool"), STATION("station"), POINT("point"), DYNAMIC("dynamic");

        private final String path;

        Dataset(String path) {
            this.path = path;
        }
    }

    private final String baseUrl;
    private final String token;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public EipaClient(@Value("${application.eipa.base-url}") String baseUrl,
                      @Value("${application.eipa.token:}") String token) {
        this.baseUrl = baseUrl;
        this.token = token == null ? "" : token.trim();

        // Pliki mają kilka MB, więc dłuższy limit odczytu
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(120_000);
        this.restTemplate = new RestTemplate(factory);
    }

    public boolean isConfigured() {
        return !token.isEmpty();
    }

    // Zwraca tablicę "data" z pliku
    public JsonNode fetch(Dataset dataset) {
        if (!isConfigured()) {
            throw new IllegalStateException("Brak tokenu EIPA (application.eipa.token)");
        }
        String body = restTemplate.getForObject(baseUrl + "/" + dataset.path + "/" + token, String.class);
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("EIPA zwróciło pusty plik " + dataset.path);
        }
        try {
            JsonNode data = objectMapper.readTree(body).path("data");
            if (!data.isArray()) {
                throw new IllegalStateException("Nieoczekiwany format pliku EIPA " + dataset.path);
            }
            return data;
        } catch (IOException e) {
            throw new IllegalStateException("Nie udało się odczytać pliku EIPA " + dataset.path, e);
        }
    }
}
