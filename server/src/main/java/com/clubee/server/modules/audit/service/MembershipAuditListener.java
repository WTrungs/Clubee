package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.*;
import com.clubee.server.modules.member.api.MembershipActionRecorded;
import com.clubee.server.modules.member.api.MembershipStatusChanged;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class MembershipAuditListener {
    private final AuditTrail audit;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void changed(MembershipStatusChanged change) {
        audit.record(new AuditRecord(change.clubId(), change.actorId(), "CHANGE_MEMBER_STATUS", AuditObjectType.MEMBERSHIP,
            change.membershipId().toString(), "Tư cách thành viên", Map.of("status", change.fromStatus().name()),
            Map.of("status", change.toStatus().name()), change.reason()));
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void requested(MembershipActionRecorded action) {
        audit.record(new AuditRecord(action.clubId(), action.actorId(), action.action(), AuditObjectType.MEMBERSHIP,
            action.targetId().toString(), "Yêu cầu tạm nghỉ", action.before() == null ? null : Map.of("status", action.before()),
            Map.of("status", action.after()), action.reason()));
    }
}
