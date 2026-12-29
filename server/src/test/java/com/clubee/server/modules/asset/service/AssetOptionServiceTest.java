package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.asset.dto.AssetMemberOptionResponse;
import com.clubee.server.modules.asset.dto.LoanProgramOptionResponse;
import com.clubee.server.modules.asset.entity.LoanProgramType;
import com.clubee.server.modules.attendance.api.SessionProgram;
import com.clubee.server.modules.attendance.api.SessionProgramQuery;
import com.clubee.server.modules.event.api.EventProgram;
import com.clubee.server.modules.event.api.EventProgramQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.Standings;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssetOptionServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID VIEWER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T18:30:00Z");

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private EventProgramQuery eventPrograms;

	@Mock
	private SessionProgramQuery sessionPrograms;

	private LoanPrograms programs;

	private AssetOptionService optionService;

	@BeforeEach
	void setUp() {
		AssetGuard guard = new AssetGuard(membershipQuery, clubAccess, accountDirectory, mock(MemberDepartments.class));
		programs = new LoanPrograms(eventPrograms, sessionPrograms, Clock.fixed(NOW, ClockConfig.ZONE));
		optionService = new AssetOptionService(guard, programs);
	}

	@Test
	void custodianCandidatesAreRefusedToOutsidersAndPlainMembers() {
		when(membershipQuery.findCurrent(CLUB_ID, VIEWER_ID)).thenReturn(Optional.empty());
		assertThat(codeOf(() -> optionService.custodianCandidates(CLUB_ID, VIEWER_ID, null)))
			.isEqualTo(ErrorCode.NOT_A_MEMBER);

		viewer(AccessView.NONE);
		assertThat(codeOf(() -> optionService.custodianCandidates(CLUB_ID, VIEWER_ID, null)))
			.isEqualTo(ErrorCode.FORBIDDEN);
	}

	@Test
	void custodianCandidatesAreWorkingMembersSortedInVietnameseAndSearchedWithoutAccents() {
		viewer(new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_ASSETS)));
		PersonName ha = new PersonName(UUID.randomUUID(), "Đặng Thu Hà");
		PersonName an = new PersonName(UUID.randomUUID(), "Ân Văn An");
		PersonName binh = new PersonName(UUID.randomUUID(), "Bùi Bình");
		when(membershipQuery.findWorkingByClub(CLUB_ID))
			.thenReturn(List.of(member(ha.id()), member(an.id()), member(binh.id())));
		when(accountDirectory.namesOf(List.of(ha.id(), an.id(), binh.id())))
			.thenReturn(Map.of(ha.id(), ha, an.id(), an, binh.id(), binh));

		assertThat(optionService.custodianCandidates(CLUB_ID, VIEWER_ID, " "))
			.extracting(AssetMemberOptionResponse::fullName)
			.containsExactly("Ân Văn An", "Bùi Bình", "Đặng Thu Hà");
		assertThat(optionService.custodianCandidates(CLUB_ID, VIEWER_ID, "dang thu"))
			.containsExactly(new AssetMemberOptionResponse(ha.id(), "Đặng Thu Hà", null));
	}

	@Test
	void loanProgramsNeedOnlyMembership() {
		when(membershipQuery.findCurrent(CLUB_ID, VIEWER_ID)).thenReturn(Optional.empty());

		assertThat(codeOf(() -> optionService.loanPrograms(CLUB_ID, VIEWER_ID))).isEqualTo(ErrorCode.NOT_A_MEMBER);
		verifyNoInteractions(eventPrograms, sessionPrograms, clubAccess);
	}

	@Test
	void loanProgramsMergeEventsAndSessionsByStartDay() {
		viewer(null);
		EventProgram concert = new EventProgram(UUID.randomUUID(), "Đêm nhạc",
			Instant.parse("2026-11-20T17:30:00Z"), Instant.parse("2026-11-21T10:00:00Z"));
		SessionProgram weekly = new SessionProgram(UUID.randomUUID(), "Sinh hoạt tuần",
			Instant.parse("2026-11-20T18:00:00Z"), Instant.parse("2026-11-20T20:00:00Z"));
		SessionProgram first = new SessionProgram(UUID.randomUUID(), "Tập đàn",
			Instant.parse("2026-11-12T01:00:00Z"), Instant.parse("2026-11-12T03:00:00Z"));
		when(eventPrograms.approvedPrograms(CLUB_ID)).thenReturn(List.of(concert));
		when(sessionPrograms.unfinishedPrograms(CLUB_ID, TODAY.plusDays(60))).thenReturn(List.of(weekly, first));

		assertThat(optionService.loanPrograms(CLUB_ID, VIEWER_ID)).containsExactly(
			option(LoanProgramType.SESSION, first.id(), "Tập đàn ngày 12/11/2026", 12, 12),
			option(LoanProgramType.EVENT, concert.id(), "Đêm nhạc", 21, 21),
			option(LoanProgramType.SESSION, weekly.id(), "Sinh hoạt tuần ngày 21/11/2026", 21, 21));
	}

	@Test
	void findsAProgramOnlyByItsTypeAndId() {
		EventProgram concert = new EventProgram(UUID.randomUUID(), "Đêm nhạc", NOW, NOW.plusSeconds(3600));
		when(eventPrograms.approvedPrograms(CLUB_ID)).thenReturn(List.of(concert));
		when(sessionPrograms.unfinishedPrograms(any(), any())).thenReturn(List.of());

		assertThat(programs.find(CLUB_ID, "EVENT", concert.id().toString())).isPresent();
		assertThat(programs.find(CLUB_ID, "SESSION", concert.id().toString())).isEmpty();
		assertThat(programs.find(CLUB_ID, null, concert.id().toString())).isEmpty();
		assertThat(programs.find(CLUB_ID, "EVENT", UUID.randomUUID().toString())).isEmpty();
		assertThat(programs.find(CLUB_ID, "EVENT", "khong-phai-ma")).isEmpty();
		assertThat(programs.find(CLUB_ID, "EVENT", "")).isEmpty();
	}

	private static LoanProgramOptionResponse option(
			LoanProgramType type, UUID id, String name, int startDay, int endDay) {
		return new LoanProgramOptionResponse(
			type, id, name, LocalDate.of(2026, 11, startDay), LocalDate.of(2026, 11, endDay));
	}

	private static ErrorCode codeOf(Runnable call) {
		try {
			call.run();
		}
		catch (BusinessException ex) {
			return ex.getErrorCode();
		}
		return null;
	}

	private void viewer(AccessView access) {
		when(membershipQuery.findCurrent(CLUB_ID, VIEWER_ID)).thenReturn(Optional.of(member(VIEWER_ID)));
		if (access != null) {
			Standings.given(clubAccess, CLUB_ID, VIEWER_ID, MemberStatus.ACTIVE, access);
		}
	}

	private static MembershipView member(UUID accountId) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1));
	}

}
