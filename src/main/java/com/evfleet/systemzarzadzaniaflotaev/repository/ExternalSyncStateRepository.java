package com.evfleet.systemzarzadzaniaflotaev.repository;

import com.evfleet.systemzarzadzaniaflotaev.model.ExternalSyncState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repozytorium stanu synchronizacji z zewnętrznymi źródłami. */
@Repository
public interface ExternalSyncStateRepository extends JpaRepository<ExternalSyncState, String> {
}
