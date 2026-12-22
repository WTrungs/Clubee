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
@Table(name = "dues_campaign")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DuesCampaign extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(nullable = false)
	private long amount;

	@Column(name = "due_on", nullable = false)
	private LocalDate dueOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private DuesCampaignStatus status;

	@Column(name = "opened_by", nullable = false, updatable = false)
	private UUID openedBy;

	@Column(name = "opened_at", nullable = false, updatable = false)
	private Instant openedAt;

	@Column(name = "closed_by")
	private UUID closedBy;

	@Column(name = "closed_at")
	private Instant closedAt;

	public static DuesCampaign open(UUID clubId, String name, long amount, LocalDate dueOn, UUID openedBy,
		Instant now) {
		DuesCampaign campaign = new DuesCampaign();
		campaign.clubId = clubId;
		campaign.name = name;
		campaign.amount = amount;
		campaign.dueOn = dueOn;
		campaign.status = DuesCampaignStatus.OPEN;
		campaign.openedBy = openedBy;
		campaign.openedAt = now;
		return campaign;
	}

	public boolean isOpen() {
		return status == DuesCampaignStatus.OPEN;
	}

	public void rename(String name) {
		this.name = name;
	}

	public void reschedule(LocalDate dueOn) {
		this.dueOn = dueOn;
	}

	public void changeAmount(long amount) {
		this.amount = amount;
	}

	public void close(UUID closedBy, Instant now) {
		this.status = DuesCampaignStatus.CLOSED;
		this.closedBy = closedBy;
		this.closedAt = now;
	}

}
