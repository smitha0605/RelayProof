package com.relayproof.evidence.repository;

import com.relayproof.evidence.entity.Evidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidenceRepository extends JpaRepository<Evidence, UUID> {

    List<Evidence> findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
            UUID incidentId,
            UUID teamId);

    Optional<Evidence> findByIdAndIncident_Team_Id(UUID id, UUID teamId);
}
