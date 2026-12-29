package com.clubee.server.modules.audit.service;

public record AuditLogFilter(String actorId, String objectType, String objectId, String from, String to) {
}
