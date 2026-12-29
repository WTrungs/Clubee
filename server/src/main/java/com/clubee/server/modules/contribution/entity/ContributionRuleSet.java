package com.clubee.server.modules.contribution.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.EventRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "contribution_rule_set")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContributionRuleSet extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(nullable = false, updatable = false)
	private int sequence;

	@Column(name = "effective_from", nullable = false, updatable = false)
	private Instant effectiveFrom;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	@Column(name = "attendance_present", nullable = false, updatable = false)
	private short attendancePresent;

	@Column(name = "attendance_late", nullable = false, updatable = false)
	private short attendanceLate;

	@Column(name = "attendance_excused", nullable = false, updatable = false)
	private short attendanceExcused;

	@Column(name = "attendance_absent", nullable = false, updatable = false)
	private short attendanceAbsent;

	@Column(name = "task_done", nullable = false, updatable = false)
	private short taskDone;

	@Column(name = "task_late_penalty", nullable = false, updatable = false)
	private short taskLatePenalty;

	@Column(name = "role_event_lead", nullable = false, updatable = false)
	private short roleEventLead;

	@Column(name = "role_subcommittee_lead", nullable = false, updatable = false)
	private short roleSubcommitteeLead;

	@Column(name = "role_member", nullable = false, updatable = false)
	private short roleMember;

	@Column(name = "role_collaborator", nullable = false, updatable = false)
	private short roleCollaborator;

	public static ContributionRuleSet of(UUID clubId, int sequence, UUID createdBy, Instant effectiveFrom,
		ContributionRules rules) {
		ContributionRuleSet set = new ContributionRuleSet();
		set.clubId = clubId;
		set.sequence = sequence;
		set.createdBy = createdBy;
		set.effectiveFrom = effectiveFrom;
		set.attendancePresent = (short) rules.pointsFor(AttendanceMark.PRESENT);
		set.attendanceLate = (short) rules.pointsFor(AttendanceMark.LATE);
		set.attendanceExcused = (short) rules.pointsFor(AttendanceMark.EXCUSED);
		set.attendanceAbsent = (short) rules.pointsFor(AttendanceMark.ABSENT);
		set.taskDone = (short) rules.taskDone();
		set.taskLatePenalty = (short) rules.taskLatePenalty();
		set.roleEventLead = (short) rules.pointsFor(EventRole.EVENT_LEAD);
		set.roleSubcommitteeLead = (short) rules.pointsFor(EventRole.SUBCOMMITTEE_LEAD);
		set.roleMember = (short) rules.pointsFor(EventRole.MEMBER);
		set.roleCollaborator = (short) rules.pointsFor(EventRole.COLLABORATOR);
		return set;
	}

	public ContributionRules rules() {
		Map<AttendanceMark, Integer> attendance = new EnumMap<>(AttendanceMark.class);
		attendance.put(AttendanceMark.PRESENT, (int) attendancePresent);
		attendance.put(AttendanceMark.LATE, (int) attendanceLate);
		attendance.put(AttendanceMark.EXCUSED, (int) attendanceExcused);
		attendance.put(AttendanceMark.ABSENT, (int) attendanceAbsent);
		Map<EventRole, Integer> roles = new EnumMap<>(EventRole.class);
		roles.put(EventRole.EVENT_LEAD, (int) roleEventLead);
		roles.put(EventRole.SUBCOMMITTEE_LEAD, (int) roleSubcommitteeLead);
		roles.put(EventRole.MEMBER, (int) roleMember);
		roles.put(EventRole.COLLABORATOR, (int) roleCollaborator);
		return new ContributionRules(attendance, taskDone, taskLatePenalty, roles);
	}

}
