package com.clubee.server.modules.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.member.api.MainDepartment;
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
		lenient().when(memberships.findById(MEMBERSHIP)).thenReturn(Optional.of(membership));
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

	@Test
	void admitsWithoutAPendingStepOrAnnouncement() {
		var department = new MainDepartment(UUID.randomUUID(), "Chuyên môn");
		when(memberships.saveAndFlush(any())).thenAnswer(call -> {
			Membership saved = call.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", MEMBERSHIP);
			return saved;
		});

		var member = service.admit(CLUB, PERSON, MemberStatus.PROBATION, department, CHANGE);

		assertThat(member.status()).isEqualTo(MemberStatus.PROBATION);
		assertThat(member.joinedOn()).isEqualTo(TODAY);
		verify(journal).openStint(any(Membership.class), eq(department), eq(TODAY), eq(CHANGE.actorId()), eq(CHANGE.at()));
		verify(journal).statusChanged(any(Membership.class), eq(null), eq(CHANGE.actorId()), eq(CHANGE.reason()), eq(CHANGE.at()));
		verifyNoInteractions(events);
	}

	private static MembershipStatusChanged changed(MemberStatus to) {
		return new MembershipStatusChanged(CLUB, MEMBERSHIP, PERSON, CHANGE.actorId(), MemberStatus.ACTIVE, to,
			CHANGE.reason(), CHANGE.at());
	}

}
