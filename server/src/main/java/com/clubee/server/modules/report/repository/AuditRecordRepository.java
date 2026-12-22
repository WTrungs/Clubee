package com.clubee.server.modules.report.repository;

import com.clubee.server.modules.report.entity.AuditRecord;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AuditRecordRepository extends Repository<AuditRecord, UUID> {

	AuditRecord saveAndFlush(AuditRecord record);

}
