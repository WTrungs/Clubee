package com.clubee.server.modules.finance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "fund")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Fund extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private FundKind kind;

	@Column(name = "event_id", updatable = false)
	private UUID eventId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private FundStatus status;

	@Column(name = "settled_at")
	private Instant settledAt;

	@Column(name = "settled_by")
	private UUID settledBy;

	public static Fund general(UUID clubId) {
		Fund fund = new Fund();
		fund.clubId = clubId;
		fund.kind = FundKind.GENERAL;
		fund.status = FundStatus.OPEN;
		return fund;
	}

	public static Fund event(UUID clubId, UUID eventId) {
		Fund fund = new Fund();
		fund.clubId = clubId;
		fund.kind = FundKind.EVENT;
		fund.eventId = eventId;
		fund.status = FundStatus.OPEN;
		return fund;
	}

	public void settle(UUID accountId, Instant at) {
		status = FundStatus.SETTLED;
		settledBy = accountId;
		settledAt = at;
	}

	public boolean isOpen() {
		return status == FundStatus.OPEN;
	}

	public boolean isGeneral() {
		return kind == FundKind.GENERAL;
	}

}
