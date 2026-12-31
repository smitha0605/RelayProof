package com.relayproof.investigation.repository;

import com.relayproof.investigation.entity.InvestigationEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InvestigationEntryRepository
        extends JpaRepository<InvestigationEntry, UUID> {

    List<InvestigationEntry> findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
            UUID incidentId,
            UUID teamId);
}
