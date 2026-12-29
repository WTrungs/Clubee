package com.clubee.server.modules.org.api;

import java.util.UUID;

public interface EventPositionRecorder {
	void grant(UUID clubId, UUID actorId, UUID accountId, PositionRole role, UUID eventId, UUID scopeId, UUID sourceClubId, String reason);
	void finishScope(UUID clubId, UUID actorId, UUID scopeId, String reason);
	void finishEvent(UUID clubId, UUID actorId, UUID eventId, String reason);
	void finishIneligibleForPerson(UUID clubId, UUID actorId, UUID eventId, UUID accountId, String reason);
	void transferForHandover(UUID clubId, UUID actorId, UUID accountId, UUID eventId);
	void replaceHolder(UUID clubId, UUID actorId, UUID accountId, PositionRole role, UUID eventId, UUID scopeId, String reason);
}
