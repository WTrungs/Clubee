package com.clubee.server.modules.statistics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.asset.api.LoanAttentionQuery;
import com.clubee.server.modules.attendance.api.SessionAttentionQuery;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.event.api.EventAttention;
import com.clubee.server.modules.event.api.EventAttentionQuery;
import com.clubee.server.modules.finance.api.FinanceAttention;
import com.clubee.server.modules.finance.api.FinanceAttentionQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.recruitment.api.ApplicationAttentionQuery;
import com.clubee.server.modules.roster.api.RosterAttention;
import com.clubee.server.modules.roster.api.RosterAttentionQuery;
import com.clubee.server.modules.statistics.dto.NavCountsResponse;
import com.clubee.server.modules.statistics.dto.NavCountsResponse.ClubTotal;
import com.clubee.server.modules.task.api.TaskAttention;
import com.clubee.server.modules.task.api.TaskAttentionQuery;
import com.clubee.server.modules.term.api.HandoverAttentionQuery;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NavCountServiceTest {

	private final UUID accountId = UUID.randomUUID();

	private final ClubStanding busy = standing(MemberStatus.ACTIVE);

	private final ClubStanding resting = standing(MemberStatus.ON_LEAVE);

	private final ClubStanding dissolved = standing(MemberStatus.ACTIVE);

	private final UUID helpedClubId = UUID.randomUUID();

	private final UUID helpedDissolvedClubId = UUID.randomUUID();

	@Mock private ClubAccess clubAccess;
	@Mock private ClubQuery clubQuery;
	@Mock private RosterAttentionQuery roster;
	@Mock private EventAttentionQuery events;
	@Mock private SessionAttentionQuery sessions;
	@Mock private TaskAttentionQuery tasks;
	@Mock private LoanAttentionQuery loans;
	@Mock private FinanceAttentionQuery finance;
	@Mock private ApplicationAttentionQuery applications;
	@Mock private HandoverAttentionQuery handovers;

	private NavCountService service;

	@BeforeEach
	void setUp() {
		service = new NavCountService(clubAccess, clubQuery, roster, events, sessions, tasks, loans, finance,
			applications, handovers);
		List<ClubStanding> running = List.of(busy, resting);
		when(clubAccess.standingsOf(accountId)).thenReturn(List.of(busy, resting, dissolved));
		when(tasks.countFor(accountId, Set.of(busy.clubId(), resting.clubId(), dissolved.clubId()))).thenReturn(
			Map.of(busy.clubId(), new TaskAttention(2, 3), dissolved.clubId(), new TaskAttention(5, 5), helpedClubId,
				new TaskAttention(1, 0), helpedDissolvedClubId, new TaskAttention(7, 0)));
		when(clubQuery.dissolvedAmong(Set.of(busy.clubId(), resting.clubId(), dissolved.clubId(), helpedClubId,
			helpedDissolvedClubId))).thenReturn(Set.of(dissolved.clubId(), helpedDissolvedClubId));
		when(roster.countFor(accountId, running)).thenReturn(Map.of(busy.clubId(), new RosterAttention(1, 2, 3)));
		when(events.countFor(running)).thenReturn(Map.of(busy.clubId(), new EventAttention(4, 1)));
		when(sessions.countFor(accountId, running)).thenReturn(Map.of(busy.clubId(), 2));
		when(loans.countFor(running)).thenReturn(Map.of(busy.clubId(), 3));
		when(finance.countFor(accountId, running)).thenReturn(Map.of(busy.clubId(), new FinanceAttention(6, 1)));
		when(applications.countFor(running)).thenReturn(Map.of(busy.clubId(), 8));
		when(handovers.countFor(accountId, Set.of(busy.clubId()))).thenReturn(Map.of(busy.clubId(), 9));
	}

	@Test
	void chosenClubGetsItsItemsAndMyTasksCoverEveryRunningClub() {
		NavCountsResponse counts = service.countsOf(accountId, busy.clubId().toString());

		assertThat(counts.items()).isEqualTo(new NavCountsResponse.Items(6, 5, 2, 5, 3, 7, 8, 9, 3));
		assertThat(counts.detail()).isEqualTo(new NavCountsResponse.Detail(1, 2, 3, 4, 1, 3, 6, 1));
		assertThat(counts.clubs()).containsExactly(new ClubTotal(busy.clubId(), 45));
	}

	@Test
	void missingUnknownOrDissolvedClubLeavesTheItemsAtZero() {
		for (String clubId : new String[] {null, "", "sai", UUID.randomUUID().toString(),
			dissolved.clubId().toString(), resting.clubId().toString(), helpedClubId.toString()}) {
			NavCountsResponse counts = service.countsOf(accountId, clubId);
			assertThat(counts.items()).as(clubId).isEqualTo(new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, 0, 3));
			assertThat(counts.clubs()).containsExactly(new ClubTotal(busy.clubId(), 45));
		}
	}

	@Test
	void personWithoutClubsAsksNoOtherModule() {
		UUID newcomerId = UUID.randomUUID();
		when(clubAccess.standingsOf(newcomerId)).thenReturn(List.of());
		when(tasks.countFor(newcomerId, Set.of())).thenReturn(Map.of());

		NavCountsResponse counts = service.countsOf(newcomerId, busy.clubId().toString());

		assertThat(counts.items()).isEqualTo(new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, 0, 0));
		assertThat(counts.clubs()).isEmpty();
		verify(roster, never()).countFor(eq(newcomerId), any());
		verify(finance, never()).countFor(eq(newcomerId), any());
	}

	private static ClubStanding standing(MemberStatus status) {
		return new ClubStanding(UUID.randomUUID(), status, Set.of());
	}

}
