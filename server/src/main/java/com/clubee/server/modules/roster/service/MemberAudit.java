package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.member.api.MemberInfoEntry;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.roster.dto.DepartmentRefResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberAudit {

	private final AuditTrail trail;

	private final AccountDirectory accounts;

	void infoUpdated(MembershipRecord member, UUID actorId, List<MemberInfoEntry> changes) {
		Map<String, Object> before = new LinkedHashMap<>();
		Map<String, Object> after = new LinkedHashMap<>();
		changes.forEach(change -> {
			before.put(change.field().key(), change.from());
			after.put(change.field().key(), change.to());
		});
		record(member, actorId, "UPDATE_MEMBER_INFO", before, after, null);
	}

	void statusChanged(MembershipRecord member, UUID actorId, MemberStatus from, String reason) {
		record(member, actorId, "CHANGE_MEMBER_STATUS", from == null ? null : Map.of("status", from.name()),
			Map.of("status", member.status().name()), reason);
	}

	void transferred(MembershipRecord member, UUID actorId, DepartmentRefResponse from, String to) {
		Map<String, Object> before = new LinkedHashMap<>();
		before.put("department", from == null ? null : from.name());
		record(member, actorId, "TRANSFER_DEPARTMENT", before, Map.of("department", to), null);
	}

	void exported(RosterViewer viewer, long rows, String filters) {
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("rows", rows);
		after.put("filters", filters);
		trail.record(new AuditRecord(viewer.clubId(), viewer.accountId(), "EXPORT_MEMBERS", AuditObjectType.CLUB,
			viewer.clubId().toString(), viewer.club().name(), null, after, null));
	}

	private void record(MembershipRecord member, UUID actorId, String action, Map<String, Object> before,
		Map<String, Object> after, String reason) {
		PersonName person = accounts.namesOf(List.of(member.accountId())).get(member.accountId());
		trail.record(new AuditRecord(member.clubId(), actorId, action, AuditObjectType.MEMBERSHIP,
			member.id().toString(),
			"Tư cách thành viên của " + (person == null ? MemberContext.UNKNOWN_PERSON : person.fullName()), before,
			after, reason));
	}

}
