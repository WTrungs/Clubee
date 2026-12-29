package com.clubee.server.modules.finance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "advance_line")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdvanceLine extends BaseEntity {

	@Column(name = "advance_id", nullable = false, updatable = false)
	private UUID advanceId;

	@Column(nullable = false, updatable = false)
	private long amount;

	@Column(nullable = false, updatable = false, length = 200)
	private String description;

	@Column(name = "spent_on", nullable = false, updatable = false)
	private LocalDate spentOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private AdvanceLineStatus status;

	@Column(name = "submitted_at", nullable = false, updatable = false)
	private Instant submittedAt;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(length = 500)
	private String note;

	public static AdvanceLine submit(Advance advance, long amount, String description, LocalDate spentOn,
		Instant now) {
		AdvanceLine line = new AdvanceLine();
		line.advanceId = advance.getId();
		line.amount = amount;
		line.description = description;
		line.spentOn = spentOn;
		line.status = AdvanceLineStatus.SUBMITTED;
		line.submittedAt = now;
		return line;
	}

	public boolean isSubmitted() {
		return status == AdvanceLineStatus.SUBMITTED;
	}

	public void confirm(UUID decidedBy, Instant now) {
		this.status = AdvanceLineStatus.CONFIRMED;
		this.decidedBy = decidedBy;
		this.decidedAt = now;
	}

	public void returnWith(String note, UUID decidedBy, Instant now) {
		this.status = AdvanceLineStatus.RETURNED;
		this.decidedBy = decidedBy;
		this.decidedAt = now;
		this.note = note;
	}

}
