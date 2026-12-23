package com.clubee.server.modules.term.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.term.api.TermStatus;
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

	public void updatePeriod(String name, LocalDate startOn, LocalDate endOn) {
		this.name = name;
		this.startOn = startOn;
		this.endOn = endOn;
	}

}
