package com.clubee.server.modules.report.service;

import com.clubee.server.modules.report.api.AuditEntry;
import com.clubee.server.modules.report.api.AuditLog;
import com.clubee.server.modules.report.entity.AuditRecord;
import com.clubee.server.modules.report.repository.AuditRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuditLogService implements AuditLog {

	private final AuditRecordRepository repository;

	AuditLogService(AuditRecordRepository repository) {
		this.repository = repository;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditEntry entry) {
		repository.saveAndFlush(AuditRecord.from(entry));
	}

}
