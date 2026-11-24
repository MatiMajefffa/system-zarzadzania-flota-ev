package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/** Użytkownik systemu. */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User implements UserDetails {

    /** ID użytkownika (numer pracownika). */
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_seq")
    @SequenceGenerator(name = "user_seq", sequenceName = "users_id_seq", initialValue = 1000, allocationSize = 1)
    private Long id;

    /** Imię. */
    @Column(name = "first_name")
    private String firstName;

    /** Nazwisko. */
    @Column(name = "last_name")
    private String lastName;

    /** Adres e-mail. */
    @Column(unique = true)
    private String email;

    /** Zahaszowane hasło. */
    @Column(nullable = false)
    private String password;

    /** Ostatnia trasa. */
    @Column(name = "last_route")
    private String lastRoute;

    /** ID bazy. */
    @Column(name = "base_id")
    private Long baseId;

    /** Rola. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /**
     * Zwraca rolę użytkownika jako uprawnienie.
     *
     * @return uprawnienia wynikające z roli
     */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    /**
     * Zwraca ID jako login.
     *
     * @return ID użytkownika jako login
     */
    @Override
    public String getUsername() {
        return String.valueOf(id);
    }

    /**
     * Konto nie wygasa.
     *
     * @return zawsze true
     */
    @Override
    public boolean isAccountNonExpired() { return true; }

    /**
     * Konto nie jest blokowane.
     *
     * @return zawsze true
     */
    @Override
    public boolean isAccountNonLocked() { return true; }

    /**
     * Hasło nie wygasa.
     *
     * @return zawsze true
     */
    @Override
    public boolean isCredentialsNonExpired() { return true; }

    /**
     * Konto jest zawsze aktywne.
     *
     * @return zawsze true
     */
    @Override
    public boolean isEnabled() { return true; }

}