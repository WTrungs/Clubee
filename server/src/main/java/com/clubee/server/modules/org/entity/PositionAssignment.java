package com.clubee.server.modules.org.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.org.api.PositionRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "position_assignment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PositionAssignment extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "club_role_id", nullable = false, updatable = false)
	private UUID clubRoleId;

	@Column(name = "term_id", updatable = false)
	private UUID termId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private PositionRole role;

	@Enumerated(EnumType.STRING)
	@Column(name = "scope_type", nullable = false, length = 20, updatable = false)
	private ScopeType scopeType;

	@Column(name = "scope_id", nullable = false, updatable = false)
	private UUID scopeId;

	@Column(name = "start_on", nullable = false)
	private LocalDate startOn;

	@Column(name = "end_on")
	private LocalDate endOn;

	@Column(name = "assigned_by", nullable = false, updatable = false)
	private UUID assignedBy;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	@Column(name = "revoke_reason", length = 500)
	private String revokeReason;

	@Column(name = "revoked_on")
	private LocalDate revokedOn;

	@Column(name = "event_id", updatable = false)
	private UUID eventId;

	@Column(name = "assignment_snapshot", columnDefinition = "TEXT")
	private String assignmentSnapshot;

    public static PositionAssignment judge(UUID clubId, UUID accountId, ClubRole definition, UUID recruitmentId,
            LocalDate startOn, UUID actorId) {
        if (!clubId.equals(definition.getClubId()) || definition.getTemplateKey() != PositionRole.JUDGE
                || definition.getScopeType() != ScopeType.RECRUITMENT || definition.getArchivedAt() != null) {
            throw new IllegalArgumentException("Invalid judge assignment");
        }
        var position = new PositionAssignment();
        position.clubId = clubId;
        position.accountId = accountId;
        position.clubRoleId = Objects.requireNonNull(definition.getId());
        position.role = PositionRole.JUDGE;
        position.scopeType = ScopeType.RECRUITMENT;
        position.scopeId = Objects.requireNonNull(recruitmentId);
        position.startOn = Objects.requireNonNull(startOn);
        position.assignedBy = Objects.requireNonNull(actorId);
        return position;
    }

    public void finishRecruitment(LocalDate day, Instant now, String reason) {
        if (role != PositionRole.JUDGE || revokedAt != null || reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Invalid judge ending");
        }
        LocalDate ending = day.isBefore(startOn) ? startOn : day;
        if (endOn == null || ending.isBefore(endOn)) endOn = ending;
        LocalDate lastEffective = day.isBefore(startOn) ? startOn.minusDays(1) : day;
        revokedOn = lastEffective.isAfter(endOn) ? endOn : lastEffective;
        revokedAt = Objects.requireNonNull(now);
        revokeReason = reason.trim();
    }

	public void captureSnapshot(String snapshot) {
		if (assignmentSnapshot != null) throw new IllegalStateException("Assignment snapshot cannot be changed");
		assignmentSnapshot = Objects.requireNonNull(snapshot);
	}

	public static PositionAssignment assigned(UUID clubId, UUID accountId, ClubRole definition, UUID scopeId,
			LocalDate startOn, LocalDate endOn, UUID actorId, UUID termId, UUID eventId) {
		Objects.requireNonNull(definition);
		boolean eventScoped = definition.getScopeType() == ScopeType.EVENT || definition.getScopeType() == ScopeType.SUBCOMMITTEE;
		var kind = definition.getTemplateKey() == null ? (eventScoped ? PositionRole.EVENT_CUSTOM : PositionRole.CUSTOM) : definition.getTemplateKey();
		boolean standing = kind.isStanding();
		if (definition.getId() == null || !clubId.equals(definition.getClubId()) || definition.getArchivedAt() != null
				|| (standing && (termId == null || endOn == null || endOn.isBefore(startOn)
					|| (definition.getScopeType() != ScopeType.CLUB && definition.getScopeType() != ScopeType.DEPARTMENT)))
				|| (!standing && (eventId == null || termId != null || !eventScoped
					|| (kind == PositionRole.EVENT_CUSTOM ? endOn == null || endOn.isBefore(startOn) : endOn != null)
					|| (definition.getScopeType() == ScopeType.EVENT && !eventId.equals(scopeId))))
				|| (definition.getScopeType() == ScopeType.CLUB && !clubId.equals(scopeId))) {
			throw new IllegalArgumentException("Invalid position assignment");
		}
		var result = new PositionAssignment();
		result.clubId = Objects.requireNonNull(clubId);
		result.accountId = Objects.requireNonNull(accountId);
		result.clubRoleId = definition.getId();
		result.role = kind;
		result.scopeType = definition.getScopeType();
		result.scopeId = Objects.requireNonNull(scopeId);
		result.startOn = Objects.requireNonNull(startOn);
		result.endOn = endOn;
		result.assignedBy = Objects.requireNonNull(actorId);
		result.termId = termId;
		result.eventId = eventId;
		return result;
	}

	public void finishEvent(LocalDate day, Instant now, String reason) {
		if (role.isStanding() || revokedAt != null && role != PositionRole.EVENT_CUSTOM || reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("Invalid event position ending");
		}
		LocalDate last = role == PositionRole.EVENT_CUSTOM
			? (day.isAfter(startOn) ? day.minusDays(1) : startOn.minusDays(1))
			: (day.isBefore(startOn) ? startOn.minusDays(1) : day);
		if (role != PositionRole.EVENT_CUSTOM && (endOn == null || day.isBefore(endOn))) endOn = day.isBefore(startOn) ? startOn : day;
		revokedOn = last.isAfter(endOn) ? endOn : last;
		revokedAt = now;
		revokeReason = reason;
	}

	public void bindTerm(UUID termId) {
		if (!role.isStanding() || this.termId != null) {
			throw new IllegalStateException("Position term cannot be changed");
		}
		this.termId = Objects.requireNonNull(termId);
	}

	public void extendWithTerm(LocalDate oldEndOn, LocalDate newEndOn) {
		if (!role.isStanding() || termId == null || revokedAt != null || revokedOn != null
				|| !Objects.equals(endOn, oldEndOn) || !newEndOn.isAfter(oldEndOn)) {
			throw new IllegalStateException("Invalid position extension");
		}
		endOn = newEndOn;
	}

	public void adjustPeriod(LocalDate startOn, LocalDate endOn) {
		this.startOn = Objects.requireNonNull(startOn);
		this.endOn = Objects.requireNonNull(endOn);
	}

	public void revoke(LocalDate lastEffectiveOn, Instant recordedAt, String reason) {
		Objects.requireNonNull(lastEffectiveOn);
		Objects.requireNonNull(recordedAt);
		if (revokedAt != null || endOn == null || lastEffectiveOn.isAfter(endOn)
				|| lastEffectiveOn.isBefore(startOn.minusDays(1)) || reason == null || reason.isBlank()
				|| reason.trim().length() > 500) {
			throw new IllegalArgumentException("Invalid position revocation");
		}
		revokedOn = lastEffectiveOn;
		revokedAt = recordedAt;
		revokeReason = reason.trim();
	}

	public void forceRevoke(LocalDate lastEffectiveOn, Instant recordedAt, String reason) {
		if (!role.isStanding() || endOn == null || lastEffectiveOn == null || recordedAt == null
				|| lastEffectiveOn.isBefore(startOn.minusDays(1)) || lastEffectiveOn.isAfter(endOn)
				|| revokedOn != null && lastEffectiveOn.isAfter(revokedOn)
				|| reason == null || reason.strip().length() < 5 || reason.strip().length() > 500) {
			throw new IllegalArgumentException("Invalid forced position ending");
		}
		revokedOn = lastEffectiveOn;
		revokedAt = recordedAt;
		revokeReason = reason.strip();
	}

	public static PositionAssignment clubPosition(UUID clubId, UUID accountId, PositionRole role, LocalDate startOn,
		LocalDate endOn, UUID assignedBy, UUID clubRoleId) {
		if (role == PositionRole.CUSTOM) {
			throw new IllegalArgumentException("Custom positions require a custom role");
		}
		PositionAssignment position = new PositionAssignment();
		position.clubId = clubId;
		position.clubRoleId = clubRoleId;
		position.accountId = accountId;
		position.role = role;
		position.scopeType = ScopeType.CLUB;
		position.scopeId = clubId;
		position.startOn = startOn;
		position.endOn = endOn;
		position.assignedBy = assignedBy;
		return position;
	}

	public static PositionAssignment customStanding(UUID clubId, UUID accountId, ClubRole clubRole,
			ScopeType scopeType, UUID scopeId, LocalDate startOn, LocalDate endOn, UUID assignedBy, UUID termId) {
		var result = customStanding(clubId, accountId, clubRole, scopeType, scopeId, startOn, endOn, assignedBy);
		result.bindTerm(termId);
		return result;
	}

	public static PositionAssignment customStanding(UUID clubId, UUID accountId, ClubRole clubRole,
		ScopeType scopeType, UUID scopeId, LocalDate startOn, LocalDate endOn, UUID assignedBy) {
		Objects.requireNonNull(clubId);
		Objects.requireNonNull(accountId);
		Objects.requireNonNull(clubRole);
		Objects.requireNonNull(scopeType);
		Objects.requireNonNull(scopeId);
		Objects.requireNonNull(startOn);
		Objects.requireNonNull(endOn);
		Objects.requireNonNull(assignedBy);
		if (clubRole.getId() == null || !clubId.equals(clubRole.getClubId()) || clubRole.getTemplateKey() != null
			|| clubRole.getArchivedAt() != null || clubRole.getScopeType() != scopeType
			|| (scopeType != ScopeType.CLUB && scopeType != ScopeType.DEPARTMENT)
			|| (scopeType == ScopeType.CLUB && !clubId.equals(scopeId)) || endOn.isBefore(startOn)) {
			throw new IllegalArgumentException("Invalid custom standing position");
		}
		PositionAssignment position = new PositionAssignment();
		position.clubId = clubId;
		position.clubRoleId = clubRole.getId();
		position.accountId = accountId;
		position.role = PositionRole.CUSTOM;
		position.scopeType = scopeType;
		position.scopeId = scopeId;
		position.startOn = startOn;
		position.endOn = endOn;
		position.assignedBy = assignedBy;
		return position;
	}

}
