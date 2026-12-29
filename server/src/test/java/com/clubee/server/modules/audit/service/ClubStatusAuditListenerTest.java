package com.clubee.server.modules.audit.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubStatusChanged;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClubStatusAuditListenerTest {

	@Test
	void statusChangeIsLoggedWithBothStatusesAndReason() {
		AuditTrail auditTrail = mock(AuditTrail.class);
		UUID clubId = UUID.randomUUID();
		UUID actorId = UUID.randomUUID();

		new ClubStatusAuditListener(auditTrail).record(
			new ClubStatusChanged(clubId, "CLB Âm nhạc", "ACTIVE", "SUSPENDED", "Nghỉ hè dài ngày", actorId));

		verify(auditTrail).record(new AuditRecord(clubId, actorId, "CHANGE_CLUB_STATUS", AuditObjectType.CLUB,
			clubId.toString(), "CLB Âm nhạc", Map.of("status", "ACTIVE"), Map.of("status", "SUSPENDED"),
			"Nghỉ hè dài ngày"));
	}

}
