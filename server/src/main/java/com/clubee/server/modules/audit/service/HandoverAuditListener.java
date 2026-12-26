package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.term.api.HandoverChanged;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class HandoverAuditListener {
    private final AuditTrail audit;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(HandoverChanged change) {
        audit.record(new AuditRecord(change.clubId(), change.actorId(), change.action(), AuditObjectType.TERM,
            change.handoverId().toString(), change.termName(), change.before(), change.after(), null));
    }
}
