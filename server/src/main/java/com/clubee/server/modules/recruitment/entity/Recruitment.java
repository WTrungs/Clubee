package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recruitment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Recruitment extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;
    @Column(name = "opens_at", nullable = false)
    private Instant opensAt;
    @Column(name = "closes_at", nullable = false)
    private Instant closesAt;
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;
    @Column(name = "configuration", nullable = false, columnDefinition = "TEXT")
    private String configuration;
    @Column(name = "assignment_revision", nullable = false)
    private long assignmentRevision;
    @Column(name = "closed_at")
    private Instant closedAt;
    @Column(name = "close_reason", length = 500)
    private String closeReason;
    @Column(name = "finalized_at")
    private Instant finalizedAt;
    @Column(name = "response_days")
    private Integer responseDays;
    @Column(name = "reserve_call_count", nullable = false)
    private long reserveCallCount;

    public static Recruitment create(UUID clubId, UUID actorId, String name, String description, Instant opensAt, Instant closesAt, String configuration) {
        var result = new Recruitment();
        result.clubId = Objects.requireNonNull(clubId);
        result.createdBy = Objects.requireNonNull(actorId);
        result.change(name, description, opensAt, closesAt, configuration);
        return result;
    }

    public boolean change(String name, String description, Instant opensAt, Instant closesAt, String configuration) {
        if (closedAt != null || name == null || name.isBlank() || opensAt == null || closesAt == null || !closesAt.isAfter(opensAt)) {
            throw new IllegalArgumentException("Invalid recruitment change");
        }
        Objects.requireNonNull(description);
        Objects.requireNonNull(configuration);
        boolean changed = !Objects.equals(this.name, name.trim()) || !Objects.equals(this.description, description)
            || !Objects.equals(this.opensAt, opensAt) || !Objects.equals(this.closesAt, closesAt)
            || !Objects.equals(this.configuration, configuration);
        this.name = name.trim();
        this.description = Objects.requireNonNull(description);
        this.opensAt = opensAt;
        this.closesAt = closesAt;
        this.configuration = Objects.requireNonNull(configuration);
        return changed;
    }

    public RecruitmentStatus statusAt(Instant now) {
        if (closedAt != null) return RecruitmentStatus.CLOSED;
        if (finalizedAt != null) return RecruitmentStatus.RESULTS;
        if (now.isBefore(opensAt)) return RecruitmentStatus.UPCOMING;
        return now.isBefore(closesAt) ? RecruitmentStatus.OPEN : RecruitmentStatus.REVIEWING;
    }

    public void changeAssignments() {
        if (closedAt != null) throw new IllegalStateException("Recruitment is closed");
        assignmentRevision++;
    }

    public void finalizeResults(Instant at, int responseDays) {
        if (closedAt != null || finalizedAt != null || responseDays < 1) throw new IllegalStateException("Recruitment results already decided");
        finalizedAt = Objects.requireNonNull(at);
        this.responseDays = responseDays;
    }

    public void reserveCalled() {
        if (closedAt != null || finalizedAt == null) throw new IllegalStateException("Recruitment has no open results");
        reserveCallCount++;
    }

    public void close(Instant at, String reason) {
        if (closedAt != null || reason == null || reason.isBlank()) throw new IllegalStateException("Invalid recruitment closure");
        closedAt = Objects.requireNonNull(at);
        closeReason = reason.trim();
    }
}
