package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.api.EventStaffRole;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.ContributionRuleSetRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ContributionLedgerService implements ContributionLedger {

	static final Map<AttendanceMark, String> ATTENDANCE_LABELS = new EnumMap<>(Map.of(AttendanceMark.PRESENT,
		"Có mặt", AttendanceMark.LATE, "Đi muộn", AttendanceMark.EXCUSED, "Vắng có phép", AttendanceMark.ABSENT,
		"Vắng không phép"));

	static final Map<EventRole, String> ROLE_LABELS = new EnumMap<>(Map.of(EventRole.EVENT_LEAD, "Trưởng BTC",
		EventRole.SUBCOMMITTEE_LEAD, "Trưởng tiểu ban", EventRole.MEMBER, "Nhân sự BTC", EventRole.COLLABORATOR,
		"Cộng tác viên"));

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final ContributionRuleSetRepository ruleSetRepository;

	private final ContributionRecordRepository recordRepository;

	private final MembershipQuery membershipQuery;

	@Override
	@Transactional
	public void recordAttendance(ActivityRef activity, LocalDate day, Map<UUID, AttendanceMark> marks,
		Instant closedAt) {
		Optional<ContributionRuleSet> ruleSet = ruleSetAt(activity.clubId(), closedAt);
		if (ruleSet.isEmpty()) {
			return;
		}
		Set<UUID> eligible = unrecordedRosterOf(activity, ContributionSource.ATTENDANCE, day);
		marks.forEach((accountId, mark) -> add(eligible, activity, day, accountId, ContributionSource.ATTENDANCE,
			labelOf(activity, day), ATTENDANCE_LABELS.get(mark), ruleSet.get().rules().pointsFor(mark), ruleSet.get(),
			closedAt));
	}

	@Override
	@Transactional
	public void recordAttendanceEdit(ActivityRef activity, LocalDate day, UUID accountId, AttendanceMark from,
		AttendanceMark to, Instant closedAt, Instant at) {
		Optional<ContributionRuleSet> ruleSet = ruleSetAt(activity.clubId(), closedAt);
		if (ruleSet.isEmpty()) {
			return;
		}
		int before = from == null ? 0 : ruleSet.get().rules().pointsFor(from);
		String detail = "Sửa điểm danh: " + (from == null ? "chưa ghi" : ATTENDANCE_LABELS.get(from)) + " → "
			+ ATTENDANCE_LABELS.get(to);
		add(rosterOf(activity.clubId()), activity, day, accountId, ContributionSource.ATTENDANCE_EDIT,
			labelOf(activity, day), detail, ruleSet.get().rules().pointsFor(to) - before, ruleSet.get(), at);
	}

	@Override
	@Transactional
	public void recordTaskDone(ActivityRef task, UUID ownerId, Instant dueAt, Instant doneAt) {
		Optional<ContributionRuleSet> ruleSet = ruleSetAt(task.clubId(), doneAt);
		if (ruleSet.isEmpty()) {
			return;
		}
		boolean late = dueAt != null && doneAt.isAfter(dueAt);
		int points = ruleSet.get().rules().taskDone() - (late ? ruleSet.get().rules().taskLatePenalty() : 0);
		if (!recordedAccountsOf(task, ContributionSource.TASK, null).isEmpty()) {
			return;
		}
		add(rosterOf(task.clubId()), task, null, ownerId, ContributionSource.TASK, task.name(),
			late ? "Hoàn thành trễ hạn" : "Hoàn thành đúng hạn", points, ruleSet.get(), doneAt);
	}

	@Override
	@Transactional
	public void recordEventRoles(ActivityRef event, List<EventStaffRole> staff, Instant at) {
		Optional<ContributionRuleSet> ruleSet = ruleSetAt(event.clubId(), at);
		if (ruleSet.isEmpty()) {
			return;
		}
		Map<UUID, EventRole> highest = staff.stream()
			.collect(Collectors.toMap(EventStaffRole::accountId, EventStaffRole::role,
				(left, right) -> left.compareTo(right) <= 0 ? left : right,
				LinkedHashMap::new));
		Set<UUID> eligible = unrecordedRosterOf(event, ContributionSource.EVENT_ROLE, null);
		highest.forEach((accountId, role) -> add(eligible, event, null, accountId, ContributionSource.EVENT_ROLE,
			event.name(), ROLE_LABELS.get(role), ruleSet.get().rules().pointsFor(role), ruleSet.get(), at));
	}

	private Optional<ContributionRuleSet> ruleSetAt(UUID clubId, Instant at) {
		return ruleSetRepository
			.findFirstByClubIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescSequenceDesc(clubId, at);
	}

	private Set<UUID> rosterOf(UUID clubId) {
		return membershipQuery.findByStatuses(clubId, MemberStatus.ROSTER).stream()
			.map(MembershipView::accountId)
			.collect(Collectors.toSet());
	}

	private Set<UUID> recordedAccountsOf(ActivityRef ref, ContributionSource source, LocalDate day) {
		return recordRepository.findRecordedAccountIds(source, ref.type(), ref.id(), day);
	}

	private Set<UUID> unrecordedRosterOf(ActivityRef ref, ContributionSource source, LocalDate day) {
		Set<UUID> recorded = recordedAccountsOf(ref, source, day);
		return rosterOf(ref.clubId()).stream()
			.filter(accountId -> !recorded.contains(accountId))
			.collect(Collectors.toSet());
	}

	private void add(Set<UUID> eligible, ActivityRef ref, LocalDate day, UUID accountId, ContributionSource source,
		String label, String detail, int points, ContributionRuleSet ruleSet, Instant at) {
		if (points == 0 || !eligible.contains(accountId)) {
			return;
		}
		recordRepository.save(ContributionRecord.automatic(ref.clubId(), accountId, source, ref.type(), ref.id(), day,
			label, detail, points, ruleSet.getId(), at));
	}

	private static String labelOf(ActivityRef activity, LocalDate day) {
		return day == null ? activity.name() : activity.name() + " (" + day.format(DAY) + ")";
	}

}
