package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    // Zwraca użytkownika po e-mailu
    Optional<User> findByEmail(String email);

    // Zwraca użytkowników o danej roli
    List<User> findByRole(Role role);

}