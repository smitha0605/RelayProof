package com.relayproof.activity.repository;

import com.relayproof.activity.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    Page<AuditEvent> findAllByTeamIdOrderByCreatedAtDesc(UUID teamId, Pageable pageable);

    @Transactional
    void deleteAllByTeamId(UUID teamId);
}
