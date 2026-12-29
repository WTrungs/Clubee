package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.audit.entity.AuditLog;
import com.clubee.server.modules.audit.repository.AuditLogRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AuditTrailService implements AuditTrail {

	static final String UNKNOWN_PERSON = "Người dùng không còn tồn tại";

	private final AuditLogRepository repository;

	private final AccountDirectory accountDirectory;

	private final Clock clock;

	@Override
	@Transactional
	public void record(AuditRecord record) {
		List<UUID> mentioned = AuditLabels.personIds(record.before(), record.after());
		Set<UUID> people = new LinkedHashSet<>(mentioned);
		people.add(record.actorId());
		Map<UUID, PersonName> names = accountDirectory.namesOf(people);
		Map<String, Object> snapshot = new LinkedHashMap<>();
		mentioned.forEach(id -> snapshot.put(id.toString(), nameOf(names, id)));
		repository.save(AuditLog.of(Instant.now(clock), record.actorId(), nameOf(names, record.actorId()),
			record.clubId(), record.action(), record.objectType(), record.objectId(), record.objectLabel(),
			record.before(), record.after(), record.reason(), snapshot));
	}

	private static String nameOf(Map<UUID, PersonName> names, UUID accountId) {
		PersonName name = names.get(accountId);
		return name == null ? UNKNOWN_PERSON : name.fullName();
	}

}
