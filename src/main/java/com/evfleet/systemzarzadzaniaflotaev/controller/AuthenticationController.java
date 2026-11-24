package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.dto.AuthRequest;
import com.evfleet.systemzarzadzaniaflotaev.dto.AuthResponse;
import com.evfleet.systemzarzadzaniaflotaev.dto.RegisterRequest;
import com.evfleet.systemzarzadzaniaflotaev.security.AuthenticationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Endpointy rejestracji i logowania (/api/auth). */
@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "http://localhost:5173")
@RequiredArgsConstructor
public class AuthenticationController {

    /** Serwis uwierzytelniania. */
    private final AuthenticationService service;

    /**
     * Rejestruje nowego użytkownika.
     *
     * @param request dane nowego użytkownika
     * @return token i numer pracownika
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
        return ResponseEntity.ok(service.register(request));
    }

    /**
     * Loguje użytkownika i zwraca token JWT.
     *
     * @param request dane logowania
     * @return token i numer pracownika
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> authenticate(@RequestBody AuthRequest request) {
        return ResponseEntity.ok(service.authenticate(request));
    }

    /**
     * Zwraca ID pracownika po adresie e-mail.
     *
     * @param email adres e-mail
     * @return numer pracownika albo 404
     */
    @GetMapping("/get-id-by-email")
    public ResponseEntity<?> getIdByEmail(@RequestParam String email) {
        try {
            Long employeeId = service.getIdByEmail(email);
            return ResponseEntity.ok(Map.of("employeeId", employeeId));
        } catch (Exception e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }
}