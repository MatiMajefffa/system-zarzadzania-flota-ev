package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_seq")
    @SequenceGenerator(name = "user_seq", sequenceName = "users_id_seq", initialValue = 1000, allocationSize = 1)
    private Long id;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    @Column(unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(name = "last_route")
    private String lastRoute;

    @Column(name = "base_id")
    private Long baseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    // Zwraca rolę użytkownika jako uprawnienie
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    // Zwraca ID jako login
    @Override
    public String getUsername() {
        return String.valueOf(id);
    }

    // Konto nie wygasa
    @Override
    public boolean isAccountNonExpired() { return true; }

    // Konto nie jest blokowane
    @Override
    public boolean isAccountNonLocked() { return true; }

    // Hasło nie wygasa
    @Override
    public boolean isCredentialsNonExpired() { return true; }

    // Konto jest zawsze aktywne
    @Override
    public boolean isEnabled() { return true; }

}