package com.evfleet.systemzarzadzaniaflotaev.dto;
/**
 * Odpowiedź po zalogowaniu.
 *
 * @param token token JWT
 * @param employeeId numer pracownika
 */
public record AuthResponse(String token, Long employeeId) {}