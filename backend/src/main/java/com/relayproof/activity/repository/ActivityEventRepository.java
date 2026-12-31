package com.relayproof.activity.repository;

import com.relayproof.activity.entity.ActivityEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface ActivityEventRepository extends JpaRepository<ActivityEvent, UUID> {

    List<ActivityEvent> findAllByIncidentIdOrderByCreatedAtAscIdAsc(UUID incidentId);

    void deleteAllByIncidentId(UUID incidentId);

    @Modifying
    @Transactional
    @Query(value = """
            DELETE FROM activity_event AS activity
            USING incident AS incident
            WHERE activity.incident_id = incident.id
              AND incident.team_id = :teamId
            """, nativeQuery = true)
    void deleteAllForTeamId(@Param("teamId") UUID teamId);
}
