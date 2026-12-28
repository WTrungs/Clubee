package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.term.api.HandoverAppointees;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.OptionalInt;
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
class MemberActionsTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID VIEWER = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final LocalDate DAY = LocalDate.of(2026, 5, 1);

	@Mock
	private StandingPositions positions;

	@Mock
	private HandoverAppointees appointees;

	private MemberActions actions;

	@BeforeEach
	void setUp() {
		actions = new MemberActions(new MemberRanks(positions), positions, appointees);
		when(positions.authorityOf(eq(CLUB), eq(VIEWER), any())).thenReturn(OptionalInt.of(2));
		when(positions.levelOf(CLUB, PERSON)).thenReturn(OptionalInt.empty());
		when(positions.levelOf(CLUB, VIEWER)).thenReturn(OptionalInt.of(2));
		when(positions.assignable(CLUB)).thenReturn(true);
	}

	@Test
	void boardSeesEveryActionOfAnActiveMember() {
		assertThat(actions.ofMember(viewer(true), member(PERSON, MemberStatus.ACTIVE)))
			.containsExactly("PUT_ON_LEAVE", "REMOVE", "ASSIGN_POSITION", "EDIT_INFO", "TRANSFER_DEPARTMENT");
	}

	@Test
	void electedPeopleCannotBePutOnLeave() {
		when(appointees.includes(CLUB, PERSON)).thenReturn(true);

		assertThat(actions.ofMember(viewer(true), member(PERSON, MemberStatus.ACTIVE)))
			.doesNotContain("PUT_ON_LEAVE").contains("REMOVE");
	}

	@Test
	void positionsAreNotOfferedWhileTheTermCannotAssign() {
		when(positions.assignable(CLUB)).thenReturn(false);

		assertThat(actions.ofMember(viewer(true), member(PERSON, MemberStatus.ACTIVE))).doesNotContain("ASSIGN_POSITION");
	}

	@Test
	void peopleOfTheSameLevelAreOutOfReach() {
		when(positions.levelOf(CLUB, PERSON)).thenReturn(OptionalInt.of(2));

		assertThat(actions.ofMember(viewer(true), member(PERSON, MemberStatus.ACTIVE)))
			.containsExactly("ASSIGN_POSITION", "TRANSFER_DEPARTMENT");
	}

	@Test
	void viewersEditThemselvesButNeverChangeTheirOwnStatus() {
		assertThat(actions.ofMember(viewer(true), member(VIEWER, MemberStatus.ACTIVE)))
			.containsExactly("ASSIGN_POSITION", "EDIT_INFO", "TRANSFER_DEPARTMENT");
	}

	@Test
	void probationIsOfferedOnlyWhenTheClubUsesIt() {
		assertThat(actions.ofRequest(viewer(true), member(PERSON, MemberStatus.PENDING)))
			.containsExactly("APPROVE_PROBATION", "APPROVE_ACTIVE", "REJECT");
		assertThat(actions.ofRequest(viewer(false), member(PERSON, MemberStatus.PENDING)))
			.containsExactly("APPROVE_ACTIVE", "REJECT");
	}

	@Test
	void formerMembersAndPlainViewersHaveNoActions() {
		RosterViewer plain = new RosterViewer(club(true), VIEWER, Set.of());

		assertThat(actions.ofMember(viewer(true), member(PERSON, MemberStatus.LEFT))).isEmpty();
		assertThat(actions.ofMember(plain, member(PERSON, MemberStatus.ACTIVE))).isEmpty();
	}

	private static RosterViewer viewer(boolean probationStep) {
		return new RosterViewer(club(probationStep), VIEWER, EnumSet.allOf(Permission.class));
	}

	private static ClubMembershipPolicy club(boolean probationStep) {
		return new ClubMembershipPolicy(CLUB, "CLB Thử", "CT", DAY, false, false, probationStep, 7);
	}

	private static MembershipRecord member(UUID accountId, MemberStatus status) {
		return new MembershipRecord(UUID.randomUUID(), CLUB, accountId, status,
			status == MemberStatus.PENDING ? null : DAY, null, null, null, Instant.EPOCH, null, null, null, null, null, 0);
	}

}
