package com.clubee.server.modules.org.api;

import java.util.UUID;

public interface RecruitmentPositionRecorder {
    void grant(UUID clubId, UUID actorId, UUID accountId, UUID recruitmentId);
    void revoke(UUID clubId, UUID actorId, UUID accountId, UUID recruitmentId, String reason);
    void finish(UUID clubId, UUID actorId, UUID recruitmentId, String reason);
    void finishForPerson(UUID clubId, UUID actorId, UUID accountId, String reason);
}
