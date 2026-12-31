package com.relayproof.handoff.repository;

import com.relayproof.handoff.entity.HandoffEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HandoffEventRepository extends JpaRepository<HandoffEvent, UUID> {

    List<HandoffEvent> findAllByHandoff_IdOrderByCreatedAtAscIdAsc(UUID handoffId);

    void deleteAllByHandoff_Incident_Team_Id(UUID teamId);
}
