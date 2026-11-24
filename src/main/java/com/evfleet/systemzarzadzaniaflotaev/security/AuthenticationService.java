package com.evfleet.systemzarzadzaniaflotaev.security;

import com.evfleet.systemzarzadzaniaflotaev.dto.AuthRequest;
import com.evfleet.systemzarzadzaniaflotaev.dto.AuthResponse;
import com.evfleet.systemzarzadzaniaflotaev.dto.RegisterRequest;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rejestracja i logowanie użytkowników. */
@Service
@RequiredArgsConstructor
public class AuthenticationService {

    /** Repozytorium użytkowników. */
    private final UserRepository repository;
    /** Koder haseł. */
    private final PasswordEncoder passwordEncoder;
    /** Serwis tokenów JWT. */
    private final JwtService jwtService;
    /** Menedżer uwierzytelniania. */
    private final AuthenticationManager authenticationManager;

    /**
     * Rejestruje użytkownika i zwraca token.
     *
     * @param request dane nowego użytkownika
     * @return token i numer pracownika
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // Nadaje rolę menedżera po podaniu kodu
        Role assignedRole = Role.DRIVER;
        if ("6969".equals(request.secretCode())) {
            assignedRole = Role.MANAGER;
        }

        User user = User.builder()
                .firstName(request.firstname())
                .lastName(request.lastname())
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .role(assignedRole)
                .build();

        user = repository.save(user);

        var jwtToken = jwtService.generateToken(user);
        return new AuthResponse(jwtToken, user.getId());
    }

    /**
     * Loguje użytkownika i zwraca token.
     *
     * @param request dane logowania
     * @return token i numer pracownika
     */
    public AuthResponse authenticate(AuthRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        String.valueOf(request.employeeId()),
                        request.password()
                )
        );
        var user = repository.findById(request.employeeId()).orElseThrow();
        var jwtToken = jwtService.generateToken(user);
        return new AuthResponse(jwtToken, user.getId());
    }

    /**
     * Zwraca ID użytkownika po e-mailu.
     *
     * @param email adres e-mail
     * @return numer pracownika
     */
    public Long getIdByEmail(String email) {
        User user = repository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Nie znaleziono użytkownika o takim adresie e-mail."));
        return user.getId();
    }
}