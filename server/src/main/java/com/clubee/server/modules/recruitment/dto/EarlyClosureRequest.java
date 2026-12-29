package com.clubee.server.modules.recruitment.dto;

public record EarlyClosureRequest(String action, Long version, String reason) {
    public EarlyClosureRequest(Long version, String reason) { this("EARLY_CLOSE", version, reason); }
    public EarlyClosureRequest { reason = reason == null ? null : reason.trim(); }
}
