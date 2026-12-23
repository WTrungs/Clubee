package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.audit.repository.AuditLogRepository;
import com.clubee.server.modules.org.api.AuditEntry;
import com.clubee.server.modules.org.api.AuditHistoryQuery;
import com.clubee.server.modules.org.api.AuditLog;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class OrgAuditAdapter implements AuditLog, AuditHistoryQuery {
	private final AuditTrail trail;
	private final AuditLogRepository repository;
	private final JsonMapper json;

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditEntry entry) {
		var type = AuditObjectType.valueOf(entry.targetType());
		var before = read(entry.beforeValue());
		var after = read(entry.afterValue());
		trail.record(new AuditRecord(entry.clubId(), entry.actorId(), entry.action(), type, entry.targetId().toString(),
			label(before, after, entry.targetType()), before, after, entry.reason()));
	}

	@Override
	@Transactional(readOnly = true)
	public List<Entry> positionsIn(UUID clubId) {
		return repository.findByClubIdAndActionInOrderByOccurredAtDescSeqDesc(clubId, List.of("GRANT_ROLE", "REVOKE_ROLE", "ROLE_EXPIRED"))
			.stream().filter(row -> row.getObjectType() == AuditObjectType.POSITION && row.getAfter() != null && row.getAfter().containsKey("position"))
			.map(row -> new Entry(row.getId(), row.getActorId(), row.getAction(), row.getReason(),
				write(row.getBefore()), write(row.getAfter()), row.getOccurredAt())).toList();
	}

	private Map<String, Object> read(String value) {
		return value == null ? null : json.readValue(value, new TypeReference<Map<String, Object>>() {});
	}

	private String write(Map<String, Object> value) {
		return value == null ? null : json.writeValueAsString(value);
	}

	private String label(Map<String, Object> before, Map<String, Object> after, String fallback) {
		var source = after == null ? before : after;
		if (source == null) return fallback;
		if (source.get("name") instanceof String name && !name.isBlank()) return name;
		if (source.get("position") instanceof Map<?, ?> position && position.get("roleRef") instanceof Map<?, ?> role
				&& role.get("name") instanceof String name && !name.isBlank()) return name;
		return fallback;
	}
}
