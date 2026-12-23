package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SessionNoticeGuardTest {

	private final UUID clubId = UUID.randomUUID();

	private final UUID sessionId = UUID.randomUUID();

	private final UUID viewerId = UUID.randomUUID();

	@Mock
	private SessionRepository sessionRepository;

	@Mock
	private SessionGuard guard;

	@Test
	void sessionOpensOnlyForRosterMembers() {
		Instant startAt = Instant.parse("2026-11-12T11:00:00Z");
		when(sessionRepository.findByIdAndClubId(sessionId, clubId)).thenReturn(Optional.of(Session.create(clubId,
			SessionScopeType.CLUB, null, null, "Tập đàn", "", startAt, startAt.plusSeconds(3600), "Phòng A", null,
			null, viewerId)));
		when(guard.isRosterMember(clubId, viewerId)).thenReturn(false, true);

		assertThat(denial()).contains(SessionNoticeGuard.HIDDEN);
		assertThat(denial()).isEmpty();
	}

	@Test
	void missingSessionIsNotReportedAsHidden() {
		when(sessionRepository.findByIdAndClubId(sessionId, clubId)).thenReturn(Optional.empty());

		assertThat(denial()).isEmpty();
	}

	private Optional<String> denial() {
		return new SessionNoticeGuard(sessionRepository, guard)
			.denialOf(viewerId, NotificationTarget.session(clubId, sessionId));
	}

}
