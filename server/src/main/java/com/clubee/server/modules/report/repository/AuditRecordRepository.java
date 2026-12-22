package com.clubee.server.modules.report.repository;

import com.clubee.server.modules.report.entity.AuditRecord;
import java.util.UUID;
import java.util.List;
import java.util.Collection;
import org.springframework.data.repository.Repository;

public interface AuditRecordRepository extends Repository<AuditRecord, UUID> {

	AuditRecord saveAndFlush(AuditRecord record);

	List<AuditRecord> findByClubIdAndActionInOrderByCreatedAtDescIdDesc(UUID clubId, Collection<String> actions);

}
