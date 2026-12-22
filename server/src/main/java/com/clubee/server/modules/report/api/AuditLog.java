package com.clubee.server.modules.report.api;

public interface AuditLog {

	void record(AuditEntry entry);

}
