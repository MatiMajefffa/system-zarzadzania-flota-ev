package com.evfleet.systemzarzadzaniaflotaev.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Tworzenie i sprawdzanie tokenów JWT. */
@Service
public class JwtService {

    /** Klucz podpisu w formacie Base64. */
    @Value("${application.security.jwt.secret-key}")
    private String secretKey;

    /** Czas ważności tokenu w ms. */
    @Value("${application.security.jwt.expiration}")
    private long jwtExpiration;

    /**
     * Zwraca login z tokenu.
     *
     * @param token token JWT
     * @return login z tokenu
     */
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    /**
     * Odczytuje wybraną wartość z tokenu.
     *
     * @param token token JWT
     * @param claimsResolver funkcja wybierająca dane z tokenu
     * @param <T> typ wybranych danych
     * @return wybrane dane
     */
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    /**
     * Tworzy token z rolą użytkownika.
     *
     * @param userDetails użytkownik
     * @return token JWT
     */
    public String generateToken(UserDetails userDetails) {
        Map<String, Object> extraClaims = new HashMap<>();

        // Pobiera rolę użytkownika
        String role = userDetails.getAuthorities().stream()
                .findFirst()
                .map(authority -> authority.getAuthority())
                .orElse("DRIVER");

        // Dodaje rolę do tokenu
        extraClaims.put("role", role);

        return generateToken(extraClaims, userDetails);
    }

    /**
     * Tworzy podpisany token z dodatkowymi danymi.
     *
     * @param extraClaims dodatkowe dane w tokenie
     * @param userDetails użytkownik
     * @return token JWT
     */
    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return Jwts.builder()
                .claims(extraClaims)
                .subject(userDetails.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtExpiration))
                .signWith(getSignInKey(), Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Sprawdza, czy token należy do użytkownika i jest ważny.
     *
     * @param token token JWT
     * @param userDetails użytkownik
     * @return true, jeśli token należy do użytkownika i nie wygasł
     */
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
    }

    /**
     * Sprawdza, czy token wygasł.
     *
     * @param token token JWT
     * @return true, jeśli token wygasł
     */
    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    /**
     * Zwraca datę wygaśnięcia tokenu.
     *
     * @param token token JWT
     * @return data wygaśnięcia
     */
    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    /**
     * Odczytuje wszystkie dane z tokenu.
     *
     * @param token token JWT
     * @return wszystkie dane z tokenu
     */
    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Zwraca klucz do podpisu tokenów.
     *
     * @return klucz podpisu
     */
    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}