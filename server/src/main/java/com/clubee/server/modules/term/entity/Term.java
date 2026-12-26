package com.clubee.server.modules.term.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.term.api.TermStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "term")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Term extends BaseEntity {

	public static final String FIRST_TERM_NAME = "Nhiệm kỳ đầu tiên";

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(name = "start_on", nullable = false)
	private LocalDate startOn;

	@Column(name = "end_on", nullable = false)
	private LocalDate endOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TermStatus status;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "department_plan", nullable = false, columnDefinition = "jsonb")
	private List<DepartmentPlanEntry> departmentPlan = List.of();

	@Column(name = "preparation_revision", nullable = false)
	private long preparationRevision;

	public void prepare(String name, LocalDate startOn, LocalDate endOn, List<DepartmentPlanEntry> plan) {
		if (status != TermStatus.PREPARING) {
			throw new IllegalStateException("Term is not preparing");
		}
		updatePeriod(name, startOn, endOn);
		departmentPlan = List.copyOf(plan);
		preparationRevision++;
	}

	public static Term firstTerm(UUID clubId, LocalDate startOn, UUID createdBy) {
		Term term = new Term();
		term.clubId = clubId;
		term.name = FIRST_TERM_NAME;
		term.startOn = startOn;
		term.endOn = LocalDate.of(startOn.getYear() + 1, startOn.getMonth(), 1)
			.plusDays(startOn.getDayOfMonth() - 1L)
			.minusDays(1);
		term.status = TermStatus.RUNNING;
		term.createdBy = createdBy;
		return term;
	}

	public static Term of(UUID clubId, String name, LocalDate startOn, LocalDate endOn, TermStatus status,
		UUID createdBy) {
		Term term = new Term();
		term.clubId = clubId;
		term.name = name;
		term.startOn = startOn;
		term.endOn = endOn;
		term.status = status;
		term.createdBy = createdBy;
		return term;
	}

	public void extend(LocalDate endOn) {
		if (status != TermStatus.RUNNING || !endOn.isAfter(this.endOn)) {
			throw new IllegalStateException("Invalid term extension");
		}
		this.endOn = endOn;
	}

	public void startHandover() {
		if (status != TermStatus.RUNNING) throw new IllegalStateException("Term is not running");
		status = TermStatus.HANDING_OVER;
	}

	public void closeAfterHandover(LocalDate lastDay) {
		if (status != TermStatus.HANDING_OVER || !lastDay.isAfter(startOn)) throw new IllegalStateException("Invalid term closure");
		endOn = lastDay;
		status = TermStatus.CLOSED;
	}

	public void activateAfterHandover(LocalDate firstDay) {
		if (status != TermStatus.PREPARING || !endOn.isAfter(firstDay)) throw new IllegalStateException("Invalid term activation");
		startOn = firstDay;
		status = TermStatus.RUNNING;
	}

	public void updatePeriod(String name, LocalDate startOn, LocalDate endOn) {
		this.name = name;
		this.startOn = startOn;
		this.endOn = endOn;
	}

}
