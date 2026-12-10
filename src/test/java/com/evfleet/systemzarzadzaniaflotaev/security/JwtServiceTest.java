package com.evfleet.systemzarzadzaniaflotaev.security;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Testy jednostkowe tworzenia i weryfikacji tokenów JWT. */
@DisplayName("JwtService – tokeny uwierzytelniające")
class JwtServiceTest {

    /** Klucz testowy (Base64, 256 bitów). */
    private static final String SECRET = "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";
    /** Inny klucz testowy. */
    private static final String OTHER_SECRET = "5A7134743777217A25432A462D4A614E645267556B58703273357638792F423F";

    /** Testowany serwis. */
    private JwtService jwtService;
    /** Kierowca testowy. */
    private final UserDetails driver = User.withUsername("1006").password("x").roles("DRIVER").build();

    /**
     * Tworzy serwis z podanym kluczem i czasem ważności.
     *
     * @param secret klucz
     * @param expirationMs ważność tokenu [ms]
     * @return serwis JWT
     */
    private static JwtService service(String secret, long expirationMs) {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", secret);
        ReflectionTestUtils.setField(service, "jwtExpiration", expirationMs);
        return service;
    }

    /** Tworzy serwis z ważnością tokenu 24 h. */
    @BeforeEach
    void setUp() {
        jwtService = service(SECRET, 86_400_000);
    }

    /** Sprawdza, że token zawiera login i rolę użytkownika. */
    @Test
    @DisplayName("T-JWT-01: token zawiera login i rolę użytkownika")
    void tokenContainsUsernameAndRole() {
        String token = jwtService.generateToken(driver);
        assertThat(jwtService.extractUsername(token)).isEqualTo("1006");
        String role = jwtService.extractClaim(token, claims -> claims.get("role", String.class));
        assertThat(role).isEqualTo("ROLE_DRIVER");
    }

    /** Sprawdza poprawność tokenu dla jego właściciela. */
    @Test
    @DisplayName("T-JWT-02: token jest ważny dla swojego właściciela")
    void tokenValidForOwner() {
        assertThat(jwtService.isTokenValid(jwtService.generateToken(driver), driver)).isTrue();
    }

    /** Sprawdza odrzucenie tokenu innego użytkownika. */
    @Test
    @DisplayName("T-JWT-03: token innego użytkownika jest odrzucany")
    void tokenInvalidForOtherUser() {
        UserDetails other = User.withUsername("1007").password("x").roles("DRIVER").build();
        assertThat(jwtService.isTokenValid(jwtService.generateToken(driver), other)).isFalse();
    }

    /** Sprawdza odrzucenie zmodyfikowanego tokenu. */
    @Test
    @DisplayName("T-JWT-04: zmodyfikowany token jest odrzucany (zły podpis)")
    void tamperedTokenRejected() {
        String token = jwtService.generateToken(driver);
        String[] parts = token.split("\\.");
        // Podmienia treść tokenu na treść z innym loginem
        String forgedPayload = jwtService.generateToken(User.withUsername("1001").password("x").roles("MANAGER").build())
                .split("\\.")[1];
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];
        assertThatThrownBy(() -> jwtService.extractUsername(forged)).isInstanceOf(JwtException.class);
    }

    /** Sprawdza odrzucenie tokenu podpisanego innym kluczem. */
    @Test
    @DisplayName("T-JWT-05: token podpisany innym kluczem jest odrzucany")
    void tokenFromOtherKeyRejected() {
        String foreign = service(OTHER_SECRET, 86_400_000).generateToken(driver);
        assertThatThrownBy(() -> jwtService.isTokenValid(foreign, driver)).isInstanceOf(JwtException.class);
    }

    /** Sprawdza odrzucenie przeterminowanego tokenu. */
    @Test
    @DisplayName("T-JWT-06: przeterminowany token jest odrzucany")
    void expiredTokenRejected() {
        String expired = service(SECRET, -1000).generateToken(driver);
        assertThatThrownBy(() -> jwtService.isTokenValid(expired, driver)).isInstanceOf(ExpiredJwtException.class);
    }
}
