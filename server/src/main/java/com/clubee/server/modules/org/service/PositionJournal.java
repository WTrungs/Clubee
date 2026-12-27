package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.dto.PositionAuditSnapshot;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.api.AuditEntry;
import com.clubee.server.modules.org.api.AuditLog;
import com.clubee.server.modules.org.api.OrgPositionChanged;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class PositionJournal {
	private final AuditLog audit;
	private final PositionSnapshots snapshots;
	private final JsonMapper json;
	private final ApplicationEventPublisher events;

	void founder(PositionAssignment position, com.clubee.server.modules.org.entity.ClubRole role) {
		var snapshot = snapshots.current(position, role);
		var response = new PositionResponse(position.getId(), position.getRole(), snapshot.role(), snapshot.scope(), snapshot.holder(),
			position.getStartOn(), position.getEndOn(), "ACTIVE", false, null, null, snapshot.assignedBy(), java.util.List.of(), position.getVersion());
		record(position, position.getAssignedBy(), "GRANT_ROLE", position.getStartOn(), null, response, "Gán chức vụ sáng lập");
	}

	void record(PositionAssignment position, UUID actorId, String action, LocalDate effectiveOn,
			PositionResponse before, PositionResponse after, String reason) {
		var snapshot = new PositionAuditSnapshot(position.getTermId(), action, effectiveOn, after, snapshots.person(actorId));
		audit.record(new AuditEntry(position.getClubId(), actorId, action, "POSITION", position.getId(), reason,
			before == null ? null : json.writeValueAsString(before), json.writeValueAsString(snapshot)));
	}

	void notifyChange(PositionAssignment position, UUID actorId, String action, LocalDate effectiveOn, PositionResponse response) {
		events.publishEvent(new OrgPositionChanged(position.getClubId(), actorId, position.getAccountId(),
			position.getEventId(), response.roleRef().name(), action, effectiveOn));
	}
}
