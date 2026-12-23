package com.clubee.server.modules.finance.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.common.text.SearchText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "fin_transaction")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FinanceTransaction extends BaseEntity {

	private static final int DESCRIPTION_MAX = 200;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "fund_id", nullable = false, updatable = false)
	private UUID fundId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private TransactionType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 10)
	private Flow direction;

	@Column(name = "target_fund_id", updatable = false)
	private UUID targetFundId;

	@Column(nullable = false)
	private long amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 30)
	private FinanceCategory category;

	@Column(nullable = false, updatable = false, length = 500)
	private String description;

	@Getter(AccessLevel.NONE)
	@Column(name = "search_text", nullable = false, updatable = false, length = 1000)
	private String searchText;

	@Column(name = "occurred_on")
	private LocalDate occurredOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TransactionStatus status;

	@Column(name = "proposer_id", nullable = false, updatable = false)
	private UUID proposerId;

	@Column(name = "approver_id")
	private UUID approverId;

	@Column(name = "poster_id")
	private UUID posterId;

	@Column(name = "original_id", updatable = false)
	private UUID originalId;

	@Column(name = "supplement_of_id", updatable = false)
	private UUID supplementOfId;

	@Column(name = "advance_id", updatable = false)
	private UUID advanceId;

	@Column(name = "approved_amount")
	private Long approvedAmount;

	@Column(name = "actual_amount")
	private Long actualAmount;

	@Column(name = "post_note", length = 500)
	private String postNote;

	@Column(name = "rejection_reason", length = 500)
	private String rejectionReason;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "posted_at")
	private Instant postedAt;

	@Column(name = "cancelled_by")
	private UUID cancelledBy;

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	@Column(name = "cancellation_reason", length = 500)
	private String cancellationReason;

	@Column(name = "sort_date", nullable = false)
	private LocalDate sortDate;

	@Column(name = "sort_at", nullable = false)
	private Instant sortAt;

	public static FinanceTransaction income(Fund fund, long amount, FinanceCategory category, String description,
		LocalDate occurredOn, UUID actorId, Instant now) {
		FinanceTransaction transaction = base(fund, TransactionType.INCOME, Flow.IN, amount, category, description,
			actorId, occurredOn, now);
		transaction.markPosted(actorId, occurredOn, now);
		return transaction;
	}

	public static FinanceTransaction expenseProposal(Fund fund, long amount, FinanceCategory category,
		String description, UUID proposerId, LocalDate today, Instant now) {
		return base(fund, TransactionType.EXPENSE, Flow.OUT, amount, category, description, proposerId, today, now);
	}

	public static FinanceTransaction adjustment(Fund fund, FinanceTransaction original, Flow direction, long amount,
		String reason, UUID actorId, LocalDate today, Instant now) {
		FinanceTransaction transaction = base(fund, TransactionType.ADJUSTMENT, direction, amount,
			original.getCategory(), reason, actorId, today, now);
		transaction.originalId = original.getId();
		if (direction == Flow.IN) {
			transaction.markPosted(actorId, today, now);
		}
		return transaction;
	}

	public static FinanceTransaction advanceDisbursement(Fund fund, Advance advance, String description,
		UUID posterId, LocalDate disbursedOn, Instant now) {
		FinanceTransaction transaction = base(fund, TransactionType.EXPENSE, Flow.OUT, advance.getAmount(),
			advance.getCategory(), truncate(description), advance.getRequesterId(), disbursedOn, now);
		transaction.advanceId = advance.getId();
		transaction.approverId = advance.getApproverId();
		transaction.decidedAt = advance.getDecidedAt();
		transaction.markPosted(posterId, disbursedOn, now);
		return transaction;
	}

	public static FinanceTransaction advanceRefund(Fund fund, Advance advance, FinanceTransaction disbursement,
		long amount, String description, UUID actorId, LocalDate refundOn, Instant now) {
		FinanceTransaction transaction = adjustment(fund, disbursement, Flow.IN, amount, truncate(description),
			actorId, refundOn, now);
		transaction.advanceId = advance.getId();
		return transaction;
	}

	public static FinanceTransaction advanceTopUp(Fund fund, Advance advance, long amount, String description,
		LocalDate today, Instant now) {
		FinanceTransaction transaction = expenseProposal(fund, amount, advance.getCategory(), truncate(description),
			advance.getRequesterId(), today, now);
		transaction.advanceId = advance.getId();
		return transaction;
	}

	public static FinanceTransaction coHostShare(Fund fund, long amount, String description, UUID actorId,
		LocalDate today, Instant now) {
		FinanceTransaction transaction = base(fund, TransactionType.EXPENSE, Flow.OUT, amount,
			FinanceCategory.CO_HOST_SHARE, description, actorId, today, now);
		transaction.markPosted(actorId, today, now);
		return transaction;
	}

	public static FinanceTransaction transfer(Fund fund, Fund target, long amount, String description, UUID actorId,
		LocalDate today, Instant now) {
		FinanceTransaction transaction = base(fund, TransactionType.TRANSFER, Flow.OUT, amount,
			FinanceCategory.FUND_TRANSFER, description, actorId, today, now);
		transaction.targetFundId = target.getId();
		transaction.markPosted(actorId, today, now);
		return transaction;
	}

	public static FinanceTransaction supplementOf(FinanceTransaction original, long excess, LocalDate today,
		Instant now) {
		FinanceTransaction transaction = new FinanceTransaction();
		transaction.clubId = original.clubId;
		transaction.fundId = original.fundId;
		transaction.type = TransactionType.EXPENSE;
		transaction.direction = Flow.OUT;
		transaction.amount = excess;
		transaction.category = original.category;
		transaction.description = truncate("Chi vượt: " + original.description);
		transaction.status = TransactionStatus.PROPOSED;
		transaction.proposerId = original.proposerId;
		transaction.supplementOfId = original.getId();
		transaction.sortDate = today;
		transaction.sortAt = now;
		return transaction;
	}

	public boolean isPosted() {
		return status == TransactionStatus.POSTED;
	}

	public boolean isPending() {
		return TransactionStatus.PENDING.contains(status);
	}

	public boolean isAdjustmentDecrease() {
		return type == TransactionType.ADJUSTMENT && direction == Flow.OUT;
	}

	public boolean isApprovedExpense() {
		return status == TransactionStatus.APPROVED && type == TransactionType.EXPENSE;
	}

	public Flow flowFor(UUID perspectiveFundId) {
		return perspectiveFundId != null && perspectiveFundId.equals(targetFundId) ? Flow.IN : direction;
	}

	public void withdraw() {
		status = TransactionStatus.WITHDRAWN;
	}

	public void reject(UUID actorId, String reason, Instant now) {
		status = TransactionStatus.REJECTED;
		approverId = actorId;
		decidedAt = now;
		rejectionReason = reason;
	}

	public void approve(UUID actorId, Instant now) {
		status = TransactionStatus.APPROVED;
		approverId = actorId;
		decidedAt = now;
	}

	public void approveAndPostDecrease(UUID actorId, LocalDate today, Instant now) {
		approverId = actorId;
		decidedAt = now;
		markPosted(proposerId, today, now);
	}

	public void post(UUID actorId, long recorded, long actual, LocalDate spentOn, String note, Instant now) {
		approvedAmount = amount;
		actualAmount = actual;
		amount = recorded;
		postNote = note;
		markPosted(actorId, spentOn, now);
	}

	public void cancel(UUID actorId, String reason, Instant now) {
		status = TransactionStatus.CANCELLED;
		cancelledBy = actorId;
		cancelledAt = now;
		cancellationReason = reason;
	}

	private void markPosted(UUID actorId, LocalDate occurredOn, Instant now) {
		status = TransactionStatus.POSTED;
		posterId = actorId;
		postedAt = now;
		this.occurredOn = occurredOn;
		sortDate = occurredOn;
		sortAt = now;
	}

	private static FinanceTransaction base(Fund fund, TransactionType type, Flow direction, long amount,
		FinanceCategory category, String description, UUID proposerId, LocalDate sortDate, Instant now) {
		FinanceTransaction transaction = new FinanceTransaction();
		transaction.clubId = fund.getClubId();
		transaction.fundId = fund.getId();
		transaction.type = type;
		transaction.direction = direction;
		transaction.amount = amount;
		transaction.category = category;
		transaction.description = description;
		transaction.status = TransactionStatus.PROPOSED;
		transaction.proposerId = proposerId;
		transaction.sortDate = sortDate;
		transaction.sortAt = now;
		return transaction;
	}

	@PrePersist
	void indexForSearch() {
		searchText = SearchText.normalize(description);
	}

	private static String truncate(String value) {
		if (value.codePointCount(0, value.length()) <= DESCRIPTION_MAX) {
			return value;
		}
		return value.substring(0, value.offsetByCodePoints(0, DESCRIPTION_MAX));
	}

}
