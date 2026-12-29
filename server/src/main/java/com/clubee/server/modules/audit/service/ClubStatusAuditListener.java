package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubStatusChanged;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ClubStatusAuditListener {

	private static final String CHANGE_CLUB_STATUS = "CHANGE_CLUB_STATUS";

	private final AuditTrail auditTrail;

	@EventListener
	void record(ClubStatusChanged change) {
		auditTrail.record(new AuditRecord(change.clubId(), change.actorId(), CHANGE_CLUB_STATUS, AuditObjectType.CLUB,
			change.clubId().toString(), change.clubName(), Map.of("status", change.from()),
			Map.of("status", change.to()), change.reason()));
	}

}
