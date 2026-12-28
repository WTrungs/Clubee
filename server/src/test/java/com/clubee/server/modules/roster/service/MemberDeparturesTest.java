package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MemberDeparturesTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final UUID HOST = UUID.randomUUID();

	@Mock
	private MemberEventDuties duties;

	@InjectMocks
	private MemberDepartures departures;

	private final MembershipRecord member = new MembershipRecord(UUID.randomUUID(), CLUB, PERSON, MemberStatus.ACTIVE,
		null, null, null, "", Instant.EPOCH, null, null, null, null, null, 0);

	@Test
	void refusesWhenAnotherClubStartedSharingAnEventAfterTheLocksWereTaken() {
		when(duties.hostClubsOf(CLUB, PERSON)).thenReturn(Set.of(HOST));

		assertThatThrownBy(() -> departures.requireLocked(member, Set.of(), "error.member.versionConflict"))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT));
		assertThatCode(() -> departures.requireLocked(member, Set.of(HOST, UUID.randomUUID()),
			"error.member.versionConflict")).doesNotThrowAnyException();
	}

}
