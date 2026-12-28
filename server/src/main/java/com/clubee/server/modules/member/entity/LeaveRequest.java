package com.clubee.server.modules.member.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "member_leave_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveRequest extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "membership_id", nullable = false, updatable = false)
    private UUID membershipId;
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;
    @Column(nullable = false, length = 500)
    private String reason;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(name = "decided_by")
    private UUID decidedBy;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    public static LeaveRequest pending(UUID clubId, UUID membershipId, UUID accountId, String reason) {
        var request = new LeaveRequest();
        request.clubId = clubId;
        request.membershipId = membershipId;
        request.accountId = accountId;
        request.reason = reason;
        request.status = "PENDING";
        return request;
    }

    public void decide(String status, UUID actorId, String note, Instant at) {
        if (!"PENDING".equals(this.status) || !java.util.Set.of("APPROVED", "REJECTED", "WITHDRAWN", "CLOSED").contains(status)) {
            throw new IllegalStateException("Leave request is closed");
        }
        this.status = status;
        this.decidedBy = actorId;
        this.decisionNote = note;
        this.decidedAt = at;
    }
}
