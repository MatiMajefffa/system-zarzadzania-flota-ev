package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Czas ostatniego pobrania danych z zewnętrznego źródła. */
@Entity
@Table(name = "external_sync_state")
@Getter
@Setter
public class ExternalSyncState {

    /** Nazwa stanu pobierania statycznej listy stacji z EIPA. */
    public static final String EIPA_STATIC = "EIPA_STATIC";

    /** Nazwa źródła. */
    @Id
    private String name;

    /** Ostatnia próba pobrania. */
    private LocalDateTime lastAttemptAt;

    /** Czas ostatniego udanego pobrania. */
    private LocalDateTime lastSuccessAt;

    /** Komunikat ostatniej próby. */
    @Column(length = 500)
    private String lastMessage;
}
