package com.clubee.server.modules.roster.dto;

public record ResolveBacklogRequest(String action, String userId, String reason, Long version) {
}
