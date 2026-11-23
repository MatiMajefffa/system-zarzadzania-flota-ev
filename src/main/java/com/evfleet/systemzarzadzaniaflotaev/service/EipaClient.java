package com.evfleet.systemzarzadzaniaflotaev.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;

// Pobiera pliki z danymi stacji z EIPA
@Component
public class EipaClient {

    // Pliki danych EIPA
    public enum Dataset {
        POOL("pool"), STATION("station"), POINT("point"), DYNAMIC("dynamic");

        private final String path;

        // Tworzy plik danych ze ścieżką w adresie
        Dataset(String path) {
            this.path = path;
        }
    }

    private final String baseUrl;
    private final String token;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Tworzy klienta z adresem i tokenem EIPA
    public EipaClient(@Value("${application.eipa.base-url}") String baseUrl,
                      @Value("${application.eipa.token:}") String token) {
        this.baseUrl = baseUrl;
        this.token = token == null ? "" : token.trim();

        // Ustawia limity czasu połączenia
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(120_000);
        this.restTemplate = new RestTemplate(factory);
    }

    // Sprawdza, czy ustawiono token EIPA
    public boolean isConfigured() {
        return !token.isEmpty();
    }

    // Pobiera plik EIPA i zwraca jego dane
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
