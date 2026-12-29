package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import com.clubee.server.modules.contribution.entity.ContributionRules;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

final class ContributionFixtures {

	static final UUID CLUB_ID = UUID.fromString("00000000-0000-0000-0000-00000000c1b0");

	static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	static final Set<Permission> BOARD = EnumSet.of(Permission.KPI_01, Permission.KPI_02, Permission.KPI_03,
		Permission.KPI_04);

	private ContributionFixtures() {
	}

	static ContributionViewer viewer(UUID accountId, Set<Permission> permissions) {
		return new ContributionViewer(new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), false),
			accountId, permissions);
	}

	static ContributionViewer dissolvedViewer(UUID accountId, Set<Permission> permissions) {
		return new ContributionViewer(new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), true),
			accountId, permissions);
	}

	static MembershipView member(UUID accountId) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2025, 9, 1));
	}

	static ContributionRules rules(int present, int absent, int taskDone, int latePenalty, int lead, int member) {
		return new ContributionRules(Map.of(AttendanceMark.PRESENT, present, AttendanceMark.LATE, 1,
			AttendanceMark.EXCUSED, 0, AttendanceMark.ABSENT, absent), taskDone, latePenalty,
			Map.of(EventRole.EVENT_LEAD, lead, EventRole.SUBCOMMITTEE_LEAD, 5, EventRole.MEMBER, member,
				EventRole.COLLABORATOR, 0));
	}

	static ContributionRuleSet ruleSet(int sequence, UUID createdBy, Instant effectiveFrom, ContributionRules rules) {
		return persisted(ContributionRuleSet.of(CLUB_ID, sequence, createdBy, effectiveFrom, rules));
	}

	static <T> T persisted(T entity) {
		ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
		return entity;
	}

}
