package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.term.api.TermExtended;
import com.clubee.server.modules.term.api.TermExtensionContext;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class TermExtensionAuditListener {
	private final AuditTrail audit;

	@EventListener
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(TermExtended change) {
		audit.record(new AuditRecord(change.clubId(), change.actorId(), "TERM_EXTEND", AuditObjectType.TERM,
			change.termId().toString(), change.termName(), Map.of("endOn", change.fromEndOn().toString()),
			Map.of("endOn", change.toEndOn().toString(), "movedPositions", change.positions().size(),
				"positionIds", change.positions().stream().map(TermExtensionContext.MovedPosition::id).toList()), change.reason()));
	}
}
