package com.evfleet.systemzarzadzaniaflotaev.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;

/** Pobiera pliki z danymi stacji z EIPA. */
@Component
public class EipaClient {

    /** Pliki danych EIPA. */
    public enum Dataset {
        /** Pule (stacje z adresem). */
        POOL("pool"),
        /** Stacje. */
        STATION("station"),
        /** Punkty ładowania. */
        POINT("point"),
        /** Bieżące statusy i ceny punktów. */
        DYNAMIC("dynamic");

        /** Fragment adresu pliku. */
        private final String path;

        /**
         * Tworzy plik danych ze ścieżką w adresie.
         *
         * @param path fragment adresu pliku
         */
        Dataset(String path) {
            this.path = path;
        }
    }

    /** Adres API EIPA. */
    private final String baseUrl;
    /** Token dostępu do EIPA. */
    private final String token;
    /** Klient HTTP. */
    private final RestTemplate restTemplate;
    /** Parser JSON. */
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Tworzy klienta z adresem i tokenem EIPA.
     *
     * @param baseUrl adres API EIPA
     * @param token token dostępu
     */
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

    /**
     * Sprawdza, czy ustawiono token EIPA.
     *
     * @return true, jeśli token jest ustawiony
     */
    public boolean isConfigured() {
        return !token.isEmpty();
    }

    /**
     * Pobiera plik EIPA i zwraca jego dane.
     *
     * @param dataset plik do pobrania
     * @return pobrane dane JSON
     */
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
