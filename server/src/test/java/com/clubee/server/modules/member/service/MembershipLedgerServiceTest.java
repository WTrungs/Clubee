package com.clubee.server.modules.member.service;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipStatusChanged;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MembershipLedgerServiceTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final UUID MEMBERSHIP = UUID.randomUUID();

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

	private static final MembershipChange CHANGE = new MembershipChange(UUID.randomUUID(), "Đi thực tập xa",
		Instant.parse("2026-12-28T03:00:00Z"), TODAY);

	@Mock
	private MembershipRepository memberships;

	@Mock
	private MembershipJournal journal;

	@Mock
	private ApplicationEventPublisher events;

	@InjectMocks
	private MembershipLedgerService service;

	@BeforeEach
	void setUp() {
		Membership membership = Membership.of(CLUB, PERSON, MemberStatus.ACTIVE, TODAY.minusDays(30), null, null);
		ReflectionTestUtils.setField(membership, "id", MEMBERSHIP);
		when(memberships.findById(MEMBERSHIP)).thenReturn(Optional.of(membership));
	}

	@Test
	void announcesAStatusChange() {
		service.changeStatus(MEMBERSHIP, MemberStatus.ON_LEAVE, CHANGE);

		verify(events).publishEvent(changed(MemberStatus.ON_LEAVE));
	}

	@Test
	void announcesADeparture() {
		service.leave(MEMBERSHIP, MembershipExit.REMOVED, CHANGE);

		verify(events).publishEvent(changed(MemberStatus.LEFT));
	}

	private static MembershipStatusChanged changed(MemberStatus to) {
		return new MembershipStatusChanged(CLUB, MEMBERSHIP, PERSON, CHANGE.actorId(), MemberStatus.ACTIVE, to,
			CHANGE.reason(), CHANGE.at());
	}

}
