package com.clubee.server.modules.report.service;

import com.clubee.server.modules.report.api.AuditHistoryQuery;
import com.clubee.server.modules.report.repository.AuditRecordRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AuditHistoryService implements AuditHistoryQuery {
	private final AuditRecordRepository records;

	@Override
	@Transactional(readOnly = true)
	public List<Entry> positionsIn(UUID clubId) {
		return records.findByClubIdAndActionInOrderByCreatedAtDescIdDesc(clubId, List.of("GRANT_ROLE", "REVOKE_ROLE", "ROLE_EXPIRED"))
			.stream().map(record -> new Entry(record.getId(), record.getActorId(), record.getAction(), record.getReason(),
				record.getBeforeValue(), record.getAfterValue(), record.getCreatedAt())).toList();
	}
}
