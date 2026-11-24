package com.evfleet.systemzarzadzaniaflotaev.dto;
/**
 * Dane logowania.
 *
 * @param employeeId numer pracownika
 * @param password hasło
 */
public record AuthRequest(Long employeeId, String password) {}
