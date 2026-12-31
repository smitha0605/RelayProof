package com.relayproof.handoff.repository;

import com.relayproof.handoff.entity.Handoff;
import com.relayproof.handoff.entity.HandoffStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HandoffRepository extends JpaRepository<Handoff, UUID> {

    List<Handoff> findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtDesc(
            UUID incidentId,
            UUID teamId);

    Optional<Handoff> findByIdAndIncident_Team_Id(UUID id, UUID teamId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select h from Handoff h
            where h.id = :id and h.incident.team.id = :teamId
            """)
    Optional<Handoff> findByIdAndIncidentTeamIdForUpdate(
            @Param("id") UUID id,
            @Param("teamId") UUID teamId);

    boolean existsByIncident_IdAndStatusAndIdNot(
            UUID incidentId,
            HandoffStatus status,
            UUID excludedId);

    List<Handoff> findAllByReceiver_IdAndIncident_Team_IdAndStatusOrderBySubmittedAtDesc(
            UUID receiverId,
            UUID teamId,
            HandoffStatus status);
}
