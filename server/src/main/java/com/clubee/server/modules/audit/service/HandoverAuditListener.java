package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.term.api.HandoverChanged;
import com.clubee.server.modules.term.api.HandoverItemsConfirmed;
import java.util.LinkedHashMap;
import java.util.Map;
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

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordConfirmation(HandoverItemsConfirmed change) {
        if (change.reason() == null) return;
        for (var item : change.items()) {
            var after = new LinkedHashMap<String, Object>();
            after.put("status", "CONFIRMED");
            after.put("eventLead", item.eventLeadId() == null ? null : item.eventLeadId().toString());
            audit.record(new AuditRecord(change.clubId(), change.actorId(), "HANDOVER_SUBSTITUTE_CONFIRM",
                AuditObjectType.HANDOVER_ITEM, item.id().toString(), item.title(),
                Map.of("status", item.previousStatus()), after, change.reason()));
        }
    }
}
