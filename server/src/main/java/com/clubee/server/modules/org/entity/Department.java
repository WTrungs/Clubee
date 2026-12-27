package com.clubee.server.modules.org.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "org_department")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Department extends BaseEntity {
	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;
	@Column(name = "term_id", nullable = false)
	private UUID termId;
	@Column(nullable = false, length = 80)
	private String name;
	@Column(nullable = false, length = 500)
	private String description;
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DepartmentStatus status;
	@Column(name = "closed_on")
	private LocalDate closedOn;
	@Column(name = "close_reason", length = 500)
	private String closeReason;

	public static Department create(UUID clubId, UUID termId, String name, String description) {
		Department department = new Department();
		department.clubId = Objects.requireNonNull(clubId);
		department.termId = Objects.requireNonNull(termId);
		department.status = DepartmentStatus.ACTIVE;
		department.change(name, description);
		return department;
	}

	public void change(String name, String description) {
		String newName = Objects.requireNonNull(name).trim();
		String newDescription = Objects.requireNonNull(description).trim();
		if (status != DepartmentStatus.ACTIVE || newName.length() < 2 || newName.length() > 80
				|| newDescription.length() > 500) {
			throw new IllegalArgumentException("Invalid department details");
		}
		this.name = newName;
		this.description = newDescription;
	}

	public void close(LocalDate day, String reason) {
		if (status != DepartmentStatus.ACTIVE || reason == null || reason.isBlank() || reason.length() > 500) {
			throw new IllegalArgumentException("Invalid department closure");
		}
		closedOn = Objects.requireNonNull(day);
		closeReason = reason.trim();
		status = DepartmentStatus.CLOSED;
	}

	public void transferToTerm(UUID termId) {
		if (status != DepartmentStatus.ACTIVE) throw new IllegalStateException("Department is closed");
		this.termId = Objects.requireNonNull(termId);
	}
}
