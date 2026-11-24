package com.evfleet.systemzarzadzaniaflotaev.dto;

import com.evfleet.systemzarzadzaniaflotaev.model.Role;

/**
 * Dane rejestracji użytkownika.
 *
 * @param firstname imię
 * @param lastname nazwisko
 * @param email adres e-mail
 * @param password hasło
 * @param secretCode kod uprawniający do rejestracji
 * @param role rola
 */
public record RegisterRequest(
        String firstname,
        String lastname,
        String email,
        String password,
        String secretCode,
        Role role
) {}