package com.clubee.server.modules.member.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MainDepartment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "membership_department_stint")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DepartmentStint extends BaseEntity {

	@Column(name = "membership_id", nullable = false, updatable = false)
	private UUID membershipId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "person_name", nullable = false, updatable = false, length = 100)
	private String personName;

	@Column(name = "department_id", nullable = false, updatable = false)
	private UUID departmentId;

	@Column(name = "department_name", nullable = false, updatable = false, length = 80)
	private String departmentName;

	@Column(name = "from_on", nullable = false, updatable = false)
	private LocalDate fromOn;

	@Column(name = "to_on")
	private LocalDate toOn;

	@Column(name = "changed_by", updatable = false)
	private UUID changedBy;

	@Column(name = "changed_by_name", updatable = false, length = 100)
	private String changedByName;

	@Column(name = "opened_at", nullable = false, updatable = false)
	private Instant openedAt;

	public static DepartmentStint open(Membership membership, PersonName person, MainDepartment department,
		LocalDate fromOn, PersonName changedBy, Instant at) {
		DepartmentStint stint = new DepartmentStint();
		stint.membershipId = membership.getId();
		stint.clubId = membership.getClubId();
		stint.accountId = membership.getAccountId();
		stint.personName = person.fullName();
		stint.departmentId = department.id();
		stint.departmentName = department.name();
		stint.fromOn = fromOn;
		stint.changedBy = changedBy == null ? null : changedBy.id();
		stint.changedByName = changedBy == null ? null : changedBy.fullName();
		stint.openedAt = at;
		return stint;
	}

	public void close(LocalDate lastDay) {
		LocalDate earliest = fromOn.minusDays(1);
		toOn = lastDay.isBefore(earliest) ? earliest : lastDay;
	}

}
