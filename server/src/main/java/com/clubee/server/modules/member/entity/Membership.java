package com.clubee.server.modules.member.entity;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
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
@Table(name = "membership")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Membership extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MemberStatus status;

	@Column(name = "joined_on")
	private LocalDate joinedOn;

	@Column(name = "left_on")
	private LocalDate leftOn;

	@Column(name = "main_department_id")
	private UUID mainDepartmentId;

	@Column(updatable = false, length = 500)
	private String introduction;

	@Column(name = "requested_at", nullable = false)
	private Instant requestedAt;

	@Column(name = "display_title", length = 60)
	private String displayTitle;

	@Column(name = "internal_note", length = 1000)
	private String internalNote;

	@Enumerated(EnumType.STRING)
	@Column(name = "exit_kind", length = 20)
	private MembershipExit exitKind;

	@Column(name = "leave_reason", length = 500)
	private String leaveReason;

	@Column(name = "invitation_id", updatable = false)
	private UUID invitationId;

	public static Membership founder(UUID clubId, UUID accountId, LocalDate joinedOn) {
		return of(clubId, accountId, MemberStatus.ACTIVE, joinedOn, null, null);
	}

	public static Membership request(UUID clubId, UUID accountId, String introduction, UUID invitationId,
		Instant requestedAt) {
		Membership membership = of(clubId, accountId, MemberStatus.PENDING, null, null, null);
		membership.introduction = introduction;
		membership.invitationId = invitationId;
		membership.requestedAt = requestedAt;
		return membership;
	}

	public static Membership admit(UUID clubId, UUID accountId, MemberStatus status, UUID departmentId,
		LocalDate joinedOn, Instant at) {
		Membership membership = of(clubId, accountId, requireNotLeft(status), Objects.requireNonNull(joinedOn), null,
			Objects.requireNonNull(departmentId));
		membership.requestedAt = Objects.requireNonNull(at);
		return membership;
	}

	public static Membership of(UUID clubId, UUID accountId, MemberStatus status, LocalDate joinedOn,
		LocalDate leftOn, UUID mainDepartmentId) {
		Membership membership = new Membership();
		membership.clubId = clubId;
		membership.accountId = accountId;
		membership.status = status;
		membership.joinedOn = joinedOn;
		membership.leftOn = leftOn;
		membership.mainDepartmentId = mainDepartmentId;
		membership.requestedAt = joinedOn == null ? null : startOf(joinedOn);
		return membership;
	}

	@PrePersist
	void fillRequestedAt() {
		if (requestedAt == null) {
			requestedAt = Instant.now();
		}
	}

	public void describe(Instant requestedAt, String introduction, String displayTitle) {
		if (requestedAt != null) {
			this.requestedAt = requestedAt;
		}
		this.introduction = introduction;
		this.displayTitle = displayTitle;
	}

	public void assignMainDepartment(UUID departmentId) {
		this.mainDepartmentId = departmentId;
	}

	public void putOnLeave() {
		if (status != MemberStatus.ACTIVE) throw new IllegalStateException("Membership is not active");
		status = MemberStatus.ON_LEAVE;
	}

	public void returnToActive() {
		if (status != MemberStatus.ON_LEAVE) throw new IllegalStateException("Membership is not on leave");
		status = MemberStatus.ACTIVE;
	}

	public void backdateJoinedOn(LocalDate joinedOn) {
		this.joinedOn = joinedOn;
		this.requestedAt = startOf(joinedOn);
	}

	public void approve(MemberStatus status, UUID departmentId, LocalDate joinedOn) {
		this.status = requireNotLeft(status);
		this.mainDepartmentId = Objects.requireNonNull(departmentId);
		this.joinedOn = Objects.requireNonNull(joinedOn);
	}

	public void changeStatus(MemberStatus status) {
		this.status = requireNotLeft(status);
	}

	public void leave(MembershipExit exitKind, String reason, LocalDate leftOn) {
		this.status = MemberStatus.LEFT;
		this.exitKind = Objects.requireNonNull(exitKind);
		this.leaveReason = reason;
		this.leftOn = Objects.requireNonNull(leftOn);
	}

	public void changeInfo(String displayTitle, String internalNote, LocalDate joinedOn) {
		this.displayTitle = displayTitle;
		this.internalNote = internalNote;
		this.joinedOn = Objects.requireNonNull(joinedOn);
	}

	private static MemberStatus requireNotLeft(MemberStatus status) {
		if (status == MemberStatus.LEFT) {
			throw new IllegalArgumentException("Leaving needs an exit kind");
		}
		return Objects.requireNonNull(status);
	}

	private static Instant startOf(LocalDate day) {
		return day.atStartOfDay(ClockConfig.ZONE).toInstant();
	}

}
