package com.clubee.server.modules.contribution.service;

import static com.clubee.server.modules.contribution.service.ContributionFixtures.CLUB_ID;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.api.EventStaffRole;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.ContributionRuleSetRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContributionLedgerServiceTest {

	private final UUID anId = UUID.randomUUID();

	private final UUID binhId = UUID.randomUUID();

	private final UUID formerId = UUID.randomUUID();

	private final ActivityRef session = new ActivityRef(CLUB_ID, ContributionRefType.SESSION, UUID.randomUUID(),
		"Sinh hoạt tháng 12");

	private final ContributionRuleSet ruleSet = ContributionFixtures.ruleSet(1, UUID.randomUUID(),
		NOW.minusSeconds(86_400), ContributionFixtures.rules(10, -5, 8, 3, 20, 10));

	private final List<ContributionRecord> saved = new ArrayList<>();

	@Mock
	private ContributionRuleSetRepository ruleSetRepository;

	@Mock
	private ContributionRecordRepository recordRepository;

	@Mock
	private MembershipQuery membershipQuery;

	private ContributionLedgerService ledger;

	@BeforeEach
	void setUp() {
		ledger = new ContributionLedgerService(ruleSetRepository, recordRepository, membershipQuery);
		when(ruleSetRepository.findFirstByClubIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescSequenceDesc(
			eq(CLUB_ID), any())).thenReturn(Optional.of(ruleSet));
		when(membershipQuery.findByStatuses(CLUB_ID, MemberStatus.ROSTER)).thenReturn(List.of(
			ContributionFixtures.member(anId), ContributionFixtures.member(binhId)));
		when(recordRepository.save(any())).thenAnswer(invocation -> {
			saved.add(invocation.getArgument(0));
			return invocation.getArgument(0);
		});
	}

	@Test
	void closingAttendanceSkipsZeroPointsAndPeopleOffRoster() {
		Map<UUID, AttendanceMark> marks = new LinkedHashMap<>();
		marks.put(anId, AttendanceMark.PRESENT);
		marks.put(binhId, AttendanceMark.EXCUSED);
		marks.put(formerId, AttendanceMark.PRESENT);

		ledger.recordAttendance(session, LocalDate.of(2026, 12, 5), marks, NOW);

		assertThat(saved).singleElement().satisfies(record -> {
			assertThat(record.getAccountId()).isEqualTo(anId);
			assertThat(record.getSource()).isEqualTo(ContributionSource.ATTENDANCE);
			assertThat(record.getPoints()).isEqualTo(10);
			assertThat(record.getRefLabel()).isEqualTo("Sinh hoạt tháng 12 (05/12/2026)");
			assertThat(record.getDetail()).isEqualTo("Có mặt");
			assertThat(record.getRefType()).isEqualTo(ContributionRefType.SESSION);
			assertThat(record.getRefDay()).isEqualTo(LocalDate.of(2026, 12, 5));
			assertThat(record.getRuleSetId()).isEqualTo(ruleSet.getId());
			assertThat(record.getRecordedAt()).isEqualTo(NOW);
		});
	}

	@Test
	void nothingIsRecordedBeforeTheFirstRuleSet() {
		when(ruleSetRepository.findFirstByClubIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescSequenceDesc(
			eq(CLUB_ID), any())).thenReturn(Optional.empty());

		ledger.recordAttendance(session, null, Map.of(anId, AttendanceMark.PRESENT), NOW);
		ledger.recordTaskDone(new ActivityRef(CLUB_ID, ContributionRefType.TASK, UUID.randomUUID(), "Viết kế hoạch"),
			anId, NOW, NOW);

		verify(recordRepository, never()).save(any());
	}

	@Test
	void editAfterClosingUsesRulesAtClosingTime() {
		Instant closedAt = NOW.minusSeconds(3_600);

		ledger.recordAttendanceEdit(session, null, anId, AttendanceMark.ABSENT, AttendanceMark.PRESENT, closedAt, NOW);

		verify(ruleSetRepository).findFirstByClubIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescSequenceDesc(
			CLUB_ID, closedAt);
		assertThat(saved).singleElement().satisfies(record -> {
			assertThat(record.getSource()).isEqualTo(ContributionSource.ATTENDANCE_EDIT);
			assertThat(record.getPoints()).isEqualTo(15);
			assertThat(record.getDetail()).isEqualTo("Sửa điểm danh: Vắng không phép → Có mặt");
			assertThat(record.getRefLabel()).isEqualTo("Sinh hoạt tháng 12");
			assertThat(record.getRecordedAt()).isEqualTo(NOW);
		});
	}

	@Test
	void lateTaskLosesPenalty() {
		ActivityRef task = new ActivityRef(CLUB_ID, ContributionRefType.TASK, UUID.randomUUID(), "Viết kế hoạch");

		ledger.recordTaskDone(task, anId, NOW.minusSeconds(60), NOW);
		ledger.recordTaskDone(task, binhId, NOW.plusSeconds(60), NOW);

		assertThat(saved).extracting(ContributionRecord::getPoints).containsExactly(5, 8);
		assertThat(saved).extracting(ContributionRecord::getDetail)
			.containsExactly("Hoàn thành trễ hạn", "Hoàn thành đúng hạn");
	}

	@Test
	void closingTheSameDayAgainOnlyAddsPeopleNotYetRecorded() {
		LocalDate day = LocalDate.of(2026, 12, 5);
		when(recordRepository.findRecordedAccountIds(ContributionSource.ATTENDANCE, ContributionRefType.SESSION,
			session.id(), day)).thenReturn(Set.of(anId));
		Map<UUID, AttendanceMark> marks = Map.of(anId, AttendanceMark.PRESENT, binhId, AttendanceMark.PRESENT);

		ledger.recordAttendance(session, day, marks, NOW);
		ledger.recordAttendance(session, day.plusDays(1), marks, NOW);

		assertThat(saved).extracting(ContributionRecord::getAccountId).containsExactlyInAnyOrder(binhId, anId, binhId);
		assertThat(saved).extracting(ContributionRecord::getRefDay)
			.containsExactlyInAnyOrder(day, day.plusDays(1), day.plusDays(1));
	}

	@Test
	void approvedTaskIsRecordedOnce() {
		ActivityRef task = new ActivityRef(CLUB_ID, ContributionRefType.TASK, UUID.randomUUID(), "Viết kế hoạch");
		when(recordRepository.findRecordedAccountIds(ContributionSource.TASK, ContributionRefType.TASK, task.id(),
			null)).thenReturn(Set.of(anId));

		ledger.recordTaskDone(task, binhId, NOW, NOW);

		assertThat(saved).isEmpty();
	}

	@Test
	void eventRolesAreRecordedOncePerPerson() {
		ActivityRef event = new ActivityRef(CLUB_ID, ContributionRefType.EVENT, UUID.randomUUID(), "Đêm nhạc");
		when(recordRepository.findRecordedAccountIds(ContributionSource.EVENT_ROLE, ContributionRefType.EVENT,
			event.id(), null)).thenReturn(Set.of(anId));

		ledger.recordEventRoles(event, List.of(new EventStaffRole(anId, EventRole.EVENT_LEAD),
			new EventStaffRole(binhId, EventRole.MEMBER)), NOW);

		assertThat(saved).extracting(ContributionRecord::getAccountId).containsExactly(binhId);
	}

	@Test
	void repeatedAttendanceEditsAreAllRecorded() {
		ledger.recordAttendanceEdit(session, null, anId, AttendanceMark.ABSENT, AttendanceMark.PRESENT, NOW, NOW);
		ledger.recordAttendanceEdit(session, null, anId, AttendanceMark.PRESENT, AttendanceMark.LATE, NOW, NOW);

		assertThat(saved).extracting(ContributionRecord::getPoints).containsExactly(15, -9);
	}

	@Test
	void eventRolesKeepHighestRolePerPerson() {
		ActivityRef event = new ActivityRef(CLUB_ID, ContributionRefType.EVENT, UUID.randomUUID(), "Đêm nhạc");

		ledger.recordEventRoles(event, List.of(new EventStaffRole(anId, EventRole.MEMBER),
			new EventStaffRole(anId, EventRole.EVENT_LEAD), new EventStaffRole(binhId, EventRole.COLLABORATOR)), NOW);

		assertThat(saved).singleElement().satisfies(record -> {
			assertThat(record.getAccountId()).isEqualTo(anId);
			assertThat(record.getPoints()).isEqualTo(20);
			assertThat(record.getDetail()).isEqualTo("Trưởng BTC");
			assertThat(record.getRefLabel()).isEqualTo("Đêm nhạc");
		});
	}

}
