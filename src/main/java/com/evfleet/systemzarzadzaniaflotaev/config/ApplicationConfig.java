package com.evfleet.systemzarzadzaniaflotaev.config;

import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Konfiguracja uwierzytelniania użytkowników. */
@Configuration
@RequiredArgsConstructor
public class ApplicationConfig {

    /** Repozytorium użytkowników. */
    private final UserRepository repository;

    /**
     * Wczytuje pracownika po ID podanym jako login.
     *
     * @return serwis wczytujący użytkownika po numerze pracownika
     */
    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            try {
                Long employeeId = Long.parseLong(username);
                return repository.findById(employeeId)
                        .orElseThrow(() -> new UsernameNotFoundException("Nie znaleziono pracownika o ID: " + employeeId));
            } catch (NumberFormatException e) {
                throw new UsernameNotFoundException("ID pracownika musi być liczbą!");
            }
        };
    }

    /**
     * Tworzy dostawcę uwierzytelniania z hasłami BCrypt.
     *
     * @return dostawca uwierzytelniania z bazy danych
     */
    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService());
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    /**
     * Udostępnia menedżera uwierzytelniania Springa.
     *
     * @param config konfiguracja uwierzytelniania Springa
     * @return menedżer uwierzytelniania
     * @throws Exception gdy nie da się utworzyć menedżera
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    /**
     * Tworzy koder haseł BCrypt.
     *
     * @return koder haseł BCrypt
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}