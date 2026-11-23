package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Czas ostatnich pobrań z zewnętrznego źródła. Trzymany w bazie, żeby limit pobrań EIPA
 * był pilnowany także po restarcie aplikacji.
 */
@Entity
@Table(name = "external_sync_state")
@Getter
@Setter
public class ExternalSyncState {

    public static final String EIPA_STATIC = "EIPA_STATIC";

    @Id
    private String name;

    // Ostatnia próba pobrania, także nieudana (każda zużywa limit)
    private LocalDateTime lastAttemptAt;

    private LocalDateTime lastSuccessAt;

    @Column(length = 500)
    private String lastMessage;
}
