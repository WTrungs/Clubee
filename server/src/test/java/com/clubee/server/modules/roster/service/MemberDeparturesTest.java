package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.asset.api.MemberLoans;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.EventPosition;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import com.clubee.server.modules.task.api.MemberTasks;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MemberDeparturesTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final UUID HOST = UUID.randomUUID();

	@Mock
	private MembershipLedger ledger;

	@Mock
	private StandingPositions positions;

	@Mock
	private MemberEventDuties duties;

	@Mock
	private MemberTasks tasks;

	@Mock
	private MemberLoans loans;

	@Mock
	private LeaveRequests leaveRequests;

	@Mock
	private BacklogItemRepository backlog;

	@Mock
	private MemberAudit audit;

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

	@Test
	void onlyLeadPositionsWaitForAReplacementAfterRemoval() {
		EventPosition lead = position(PositionRole.EVENT_LEAD);
		EventPosition subcommitteeLead = position(PositionRole.SUBCOMMITTEE_LEAD);
		when(positions.openEventPositionsOf(CLUB, PERSON)).thenReturn(List.of(lead, subcommitteeLead,
			position(PositionRole.EVENT_CUSTOM), position(PositionRole.JUDGE)));

		departures.remove(member, "Thành viên mẫu",
			new MembershipChange(UUID.randomUUID(), "Vắng nhiều buổi", Instant.EPOCH, LocalDate.EPOCH));

		ArgumentCaptor<BacklogItem> saved = ArgumentCaptor.forClass(BacklogItem.class);
		verify(backlog, times(2)).saveAndFlush(saved.capture());
		assertThat(saved.getAllValues()).extracting(BacklogItem::getRefId)
			.containsExactly(lead.id(), subcommitteeLead.id());
	}

	private static EventPosition position(PositionRole role) {
		return new EventPosition(UUID.randomUUID(), CLUB, role, UUID.randomUUID(), UUID.randomUUID());
	}

}
