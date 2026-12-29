package com.clubee.server.modules.org.api;

import java.util.Optional;
import java.util.UUID;

public interface RecruitmentRoleSource {
    record Scope(UUID id, String name, boolean open) {
    }
    Optional<Scope> findScope(UUID clubId, UUID recruitmentId);
    boolean assigned(UUID clubId, UUID recruitmentId, UUID accountId);
}
