package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SessionNoticeGuard implements NotificationTargetGuard {

	static final String HIDDEN = "error.notification.sessionHidden";

	private final SessionRepository sessionRepository;

	private final SessionGuard guard;

	@Override
	public Set<NotificationTargetType> types() {
		return EnumSet.of(NotificationTargetType.SESSION);
	}

	@Override
	public Optional<String> denialOf(UUID accountId, NotificationTarget target) {
		return QueryParams.uuid(target.id())
			.flatMap(id -> sessionRepository.findByIdAndClubId(id, target.clubId()))
			.filter(session -> !guard.isRosterMember(session.getClubId(), accountId))
			.map(session -> HIDDEN);
	}

}
