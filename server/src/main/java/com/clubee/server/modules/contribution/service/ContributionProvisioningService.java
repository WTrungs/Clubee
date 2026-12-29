package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionProvisioning;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import com.clubee.server.modules.contribution.entity.ContributionRules;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.ContributionRuleSetRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ContributionProvisioningService implements ContributionProvisioning {

	private final ContributionRuleSetRepository ruleSetRepository;

	private final ContributionRecordRepository recordRepository;

	@Override
	@Transactional
	public UUID ensureRuleSet(UUID clubId, int sequence, UUID createdBy, Instant effectiveFrom, int attendancePresent,
		int attendanceLate, int attendanceExcused, int attendanceAbsent, int taskDone, int taskLatePenalty,
		int roleEventLead, int roleSubcommitteeLead, int roleMember, int roleCollaborator) {
		Optional<ContributionRuleSet> existing = ruleSetRepository.findByClubIdOrderBySequenceDesc(clubId).stream()
			.filter(set -> set.getSequence() == sequence)
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Map<AttendanceMark, Integer> attendance = new EnumMap<>(AttendanceMark.class);
		attendance.put(AttendanceMark.PRESENT, attendancePresent);
		attendance.put(AttendanceMark.LATE, attendanceLate);
		attendance.put(AttendanceMark.EXCUSED, attendanceExcused);
		attendance.put(AttendanceMark.ABSENT, attendanceAbsent);
		Map<EventRole, Integer> roles = new EnumMap<>(EventRole.class);
		roles.put(EventRole.EVENT_LEAD, roleEventLead);
		roles.put(EventRole.SUBCOMMITTEE_LEAD, roleSubcommitteeLead);
		roles.put(EventRole.MEMBER, roleMember);
		roles.put(EventRole.COLLABORATOR, roleCollaborator);
		ContributionRules rules = new ContributionRules(attendance, taskDone, taskLatePenalty, roles);
		return ruleSetRepository
			.saveAndFlush(ContributionRuleSet.of(clubId, sequence, createdBy, effectiveFrom, rules))
			.getId();
	}

	@Override
	@Transactional
	public void addAutomaticIfMissing(UUID clubId, UUID accountId, String source, ContributionRefType refType,
		UUID refId, LocalDate refDay, String refLabel, String detail, int points, UUID ruleSetId, Instant recordedAt) {
		ContributionSource src = ContributionSource.valueOf(source);
		Set<UUID> recorded = recordRepository.findRecordedAccountIds(src, refType, refId, refDay);
		if (recorded.contains(accountId)) {
			return;
		}
		recordRepository.save(ContributionRecord.automatic(clubId, accountId, src, refType, refId, refDay, refLabel,
			detail, points, ruleSetId, recordedAt));
	}

	@Override
	@Transactional
	public void addManualIfMissing(UUID clubId, UUID accountId, int points, String reason, UUID adjustedBy,
		Instant recordedAt) {
		boolean exists = recordRepository
			.findByClubIdAndAccountIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(
				clubId, accountId, Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2035-01-01T00:00:00Z"))
			.stream()
			.anyMatch(r -> r.getSource() == ContributionSource.MANUAL && reason.equals(r.getReason()));
		if (exists) {
			return;
		}
		recordRepository.save(ContributionRecord.manual(clubId, accountId, points, reason, adjustedBy, recordedAt));
	}

}
