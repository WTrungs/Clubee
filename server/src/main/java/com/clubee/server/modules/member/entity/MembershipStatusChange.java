package com.clubee.server.modules.member.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.member.api.MemberStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "membership_status_change")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MembershipStatusChange extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "membership_id", nullable = false, updatable = false)
    private UUID membershipId;
    @Column(name = "actor_id", nullable = false, updatable = false)
    private UUID actorId;
    @Column(name = "actor_name", nullable = false, updatable = false)
    private String actorName;
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, updatable = false)
    private MemberStatus fromStatus;
    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, updatable = false)
    private MemberStatus toStatus;
    @Column(length = 500, updatable = false)
    private String reason;
    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    public static MembershipStatusChange of(UUID clubId, UUID membershipId, UUID actorId, String actorName,
            MemberStatus from, MemberStatus to, String reason, Instant at) {
        var change = new MembershipStatusChange();
        change.clubId = clubId;
        change.membershipId = membershipId;
        change.actorId = actorId;
        change.actorName = actorName;
        change.fromStatus = from;
        change.toStatus = to;
        change.reason = reason;
        change.changedAt = at;
        return change;
    }
}
