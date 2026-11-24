package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Repozytorium użytkowników. */
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Zwraca użytkownika po e-mailu.
     *
     * @param email adres e-mail
     * @return użytkownik albo pusty wynik
     */
    Optional<User> findByEmail(String email);

    /**
     * Zwraca użytkowników o danej roli.
     *
     * @param role rola użytkownika
     * @return użytkownicy o tej roli
     */
    List<User> findByRole(Role role);

}