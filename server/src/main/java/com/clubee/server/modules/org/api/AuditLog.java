package com.clubee.server.modules.org.api;

public interface AuditLog {

	void record(AuditEntry entry);

}
