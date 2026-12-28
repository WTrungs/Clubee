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
@Table(name = "advance")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Advance extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "fund_id", nullable = false, updatable = false)
	private UUID fundId;

	@Column(name = "requester_id", nullable = false, updatable = false)
	private UUID requesterId;

	@Column(nullable = false, updatable = false)
	private long amount;

	@Column(nullable = false, updatable = false, length = 500)
	private String purpose;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 30)
	private FinanceCategory category;

	@Column(name = "settle_by", nullable = false, updatable = false)
	private LocalDate settleBy;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AdvanceStatus status;

	@Column(name = "approver_id")
	private UUID approverId;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "rejection_reason", length = 500)
	private String rejectionReason;

	@Column(name = "disbursed_by")
	private UUID disbursedBy;

	@Column(name = "disbursed_on")
	private LocalDate disbursedOn;

	@Column(name = "disbursement_tx_id")
	private UUID disbursementTxId;

	@Column(name = "pending_lines", nullable = false)
	private int pendingLines;

	@Column(name = "confirmed_amount", nullable = false)
	private long confirmedAmount;

	@Enumerated(EnumType.STRING)
	@Column(name = "closure_kind", length = 10)
	private AdvanceClosureKind closureKind;

	@Column(name = "closure_amount")
	private Long closureAmount;

	@Column(name = "closure_tx_id")
	private UUID closureTxId;

	@Column(name = "closed_by")
	private UUID closedBy;

	@Column(name = "closed_at")
	private Instant closedAt;

	@Column(name = "reminded_at", insertable = false, updatable = false)
	private Instant remindedAt;

	@Column(name = "overdue_notified_at", insertable = false, updatable = false)
	private Instant overdueNotifiedAt;

	public static Advance propose(Fund fund, UUID requesterId, long amount, String purpose,
		FinanceCategory category, LocalDate settleBy) {
		Advance advance = new Advance();
		advance.clubId = fund.getClubId();
		advance.fundId = fund.getId();
		advance.requesterId = requesterId;
		advance.amount = amount;
		advance.purpose = purpose;
		advance.category = category;
		advance.settleBy = settleBy;
		advance.status = AdvanceStatus.PROPOSED;
		return advance;
	}

	public boolean isHeld() {
		return AdvanceStatus.HELD.contains(status);
	}

	public boolean isOpen() {
		return AdvanceStatus.OPEN.contains(status);
	}

	public boolean overdueOn(LocalDate today) {
		return isHeld() && settleBy.isBefore(today);
	}

	public long difference() {
		return amount - confirmedAmount;
	}

	public void approve(UUID approverId, Instant now) {
		this.status = AdvanceStatus.APPROVED;
		this.approverId = approverId;
		this.decidedAt = now;
	}

	public void reject(UUID approverId, String reason, Instant now) {
		this.status = AdvanceStatus.REJECTED;
		this.approverId = approverId;
		this.decidedAt = now;
		this.rejectionReason = reason;
	}

	public void disburse(UUID disbursedBy, LocalDate disbursedOn, UUID transactionId) {
		this.status = AdvanceStatus.DISBURSED;
		this.disbursedBy = disbursedBy;
		this.disbursedOn = disbursedOn;
		this.disbursementTxId = transactionId;
	}

	public void lineSubmitted() {
		this.pendingLines += 1;
	}

	public void lineConfirmed(long amount) {
		this.pendingLines -= 1;
		this.confirmedAmount += amount;
		if (status == AdvanceStatus.DISBURSED) {
			this.status = AdvanceStatus.PARTIALLY_SETTLED;
		}
	}

	public void lineReturned() {
		this.pendingLines -= 1;
	}

	public void close(AdvanceClosureKind kind, long amount, UUID transactionId, UUID closedBy, Instant now) {
		this.status = AdvanceStatus.SETTLED;
		this.closureKind = kind;
		this.closureAmount = amount;
		this.closureTxId = transactionId;
		this.closedBy = closedBy;
		this.closedAt = now;
	}

}
