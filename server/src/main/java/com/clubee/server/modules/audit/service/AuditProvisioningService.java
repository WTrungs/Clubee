package com.clubee.server.modules.audit.service;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditProvisioning;
import com.clubee.server.modules.audit.entity.AuditLog;
import com.clubee.server.modules.audit.repository.AuditLogRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AuditProvisioningService implements AuditProvisioning {

	private final AuditLogRepository auditLogRepository;

	@Override
	@Transactional
	public void recordIfMissing(Instant occurredAt, UUID actorId, String actorName, UUID clubId, String action,
		AuditObjectType objectType, String objectId, String objectLabel, Map<String, Object> before,
		Map<String, Object> after, String reason) {
		boolean exists = auditLogRepository
			.findByClubIdAndActionInOrderByOccurredAtDescSeqDesc(clubId, List.of(action)).stream()
			.anyMatch(entry -> entry.getObjectId().equals(objectId) && entry.getObjectLabel().equals(objectLabel));
		if (exists) {
			return;
		}
		auditLogRepository.save(AuditLog.of(occurredAt, actorId, actorName, clubId, action, objectType, objectId,
			objectLabel, before, after, reason, Map.of()));
	}

}
