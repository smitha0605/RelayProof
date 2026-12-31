package com.relayproof.handoff.entity;

import com.relayproof.identity.entity.AppUser;
import com.relayproof.incident.entity.Incident;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "handoff")
public class Handoff {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", nullable = false)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitted_by", nullable = false)
    private AppUser submittedBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receiver_id", nullable = false)
    private AppUser receiver;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private HandoffStatus status = HandoffStatus.DRAFT;

    @Column(name = "completeness_score")
    private Integer completenessScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "submission_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> submissionSnapshot;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected Handoff() {
    }

    public Handoff(Incident incident, AppUser submittedBy, AppUser receiver) {
        this.incident = incident;
        this.submittedBy = submittedBy;
        this.receiver = receiver;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void changeReceiver(AppUser receiver) {
        this.receiver = receiver;
    }

    public void submit(int score, Map<String, Object> snapshot, Instant now) {
        this.status = HandoffStatus.SUBMITTED;
        this.completenessScore = score;
        this.submissionSnapshot = snapshot;
        this.submittedAt = now;
        this.decidedAt = null;
    }

    public void accept(Instant now) {
        this.status = HandoffStatus.ACCEPTED;
        this.decidedAt = now;
    }

    public void returnToSubmitter(Instant now) {
        this.status = HandoffStatus.RETURNED;
        this.decidedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public Incident getIncident() {
        return incident;
    }

    public AppUser getSubmittedBy() {
        return submittedBy;
    }

    public AppUser getReceiver() {
        return receiver;
    }

    public HandoffStatus getStatus() {
        return status;
    }

    public Integer getCompletenessScore() {
        return completenessScore;
    }

    public Map<String, Object> getSubmissionSnapshot() {
        return submissionSnapshot;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
