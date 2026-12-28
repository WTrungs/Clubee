package com.clubee.server.modules.member.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.member.api.MemberStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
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

	public static Membership founder(UUID clubId, UUID accountId, LocalDate joinedOn) {
		Membership membership = new Membership();
		membership.clubId = clubId;
		membership.accountId = accountId;
		membership.status = MemberStatus.ACTIVE;
		membership.joinedOn = joinedOn;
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
		return membership;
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
	}

}
