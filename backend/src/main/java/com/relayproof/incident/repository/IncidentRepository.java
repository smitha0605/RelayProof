package com.relayproof.incident.repository;

import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.entity.IncidentSeverity;
import com.relayproof.incident.entity.IncidentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    @Query("""
            select i from Incident i
            where i.team.id = :teamId
              and (:status is null or i.status = :status)
              and (:severity is null or i.severity = :severity)
              and (:query = '' or lower(i.title) like lower(concat('%', :query, '%'))
                   or lower(i.description) like lower(concat('%', :query, '%')))
            """)
    Page<Incident> searchTeamIncidents(
            @Param("teamId") UUID teamId,
            @Param("status") IncidentStatus status,
            @Param("severity") IncidentSeverity severity,
            @Param("query") String query,
            Pageable pageable);

    Optional<Incident> findByIdAndTeam_Id(UUID id, UUID teamId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Incident i where i.id = :id and i.team.id = :teamId")
    Optional<Incident> findByIdAndTeamIdForUpdate(
            @Param("id") UUID id,
            @Param("teamId") UUID teamId);

    long countByTeam_IdAndStatus(UUID teamId, IncidentStatus status);
}
