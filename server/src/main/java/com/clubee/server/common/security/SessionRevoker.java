package com.clubee.server.common.security;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SessionRevoker {

	private final FindByIndexNameSessionRepository<? extends Session> sessions;

	public void revokeAll(UUID accountId) {
		revokeAllExcept(accountId, null);
	}

	public void revokeAllExcept(UUID accountId, String keptSessionId) {
		sessions.findByPrincipalName(accountId.toString()).keySet().stream()
			.filter(sessionId -> !sessionId.equals(keptSessionId))
			.forEach(sessions::deleteById);
	}

}
