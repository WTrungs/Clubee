package com.clubee.server.modules.finance.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.finance.dto.TransactionDetailResponse;
import com.clubee.server.modules.finance.dto.TransactionTransitionRequest;
import com.clubee.server.modules.finance.entity.AttachmentPurpose;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransactionTransitions {

	private static final int NOTE_MAX = 500;

	private final FinanceGate gate;

	private final TransactionService transactionService;

	private final FundRepository fundRepository;

	private final FinanceTransactionRepository transactionRepository;

	private final Vouchers vouchers;

	private final FinanceViews views;

	private final ClubQuery clubQuery;

	private final FinanceAudit financeAudit;

	private final FinanceNotices notices;

	private final Clock clock;

	@Transactional
	public TransactionDetailResponse transition(UUID clubId, UUID transactionId, UUID accountId,
		TransactionTransitionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		FinanceTransaction transaction = transactionService.visibleTransaction(viewer, transactionId);
		Fund fund = fundRepository.findByIdAndClubId(transaction.getFundId(), clubId).orElseThrow();
		String action = request.action() == null ? "" : request.action();
		TransactionStatus from = transaction.getStatus();
		switch (action) {
			case "WITHDRAW" -> withdraw(viewer, transaction, request);
			case "APPROVE", "REJECT" -> decide(viewer, transaction, fund, request);
			case "POST" -> post(viewer, transaction, fund, request);
			case "CANCEL" -> cancel(viewer, transaction, request);
			default -> new FieldErrors().add("action", "validation.finance.action.invalid").throwIfAny();
		}
		FinanceTransaction saved = transactionRepository.saveAndFlush(transaction);
		financeAudit.statusChanged(saved, fund, from, accountId,
			"REJECT".equals(action) || "CANCEL".equals(action) ? Inputs.trim(request.reason()) : null);
		return views.detail(viewer, saved, null);
	}

	private void withdraw(FinanceViewer viewer, FinanceTransaction transaction, TransactionTransitionRequest request) {
		if (!viewer.accountId().equals(transaction.getProposerId())) {
			FinanceGate.forbid("error.finance.forbidden.withdraw");
		}
		FinanceGate.requireVersion(request.version(), transaction.getVersion(), "error.finance.version.transaction");
		requireStatus(transaction.getStatus() == TransactionStatus.PROPOSED);
		transaction.withdraw();
	}

	private void decide(FinanceViewer viewer, FinanceTransaction transaction, Fund fund,
		TransactionTransitionRequest request) {
		if (!viewer.canApprove(fund, FinanceActions.approvalOf(transaction))) {
			FinanceGate.forbid(transaction.isAdjustmentDecrease() ? "error.finance.forbidden.approveAdjustment"
				: "error.finance.forbidden.approveExpense");
		}
		if (viewer.accountId().equals(transaction.getProposerId())) {
			throw new BusinessException(ErrorCode.SELF_APPROVAL);
		}
		FinanceGate.requireVersion(request.version(), transaction.getVersion(), "error.finance.version.transaction");
		requireStatus(transaction.getStatus() == TransactionStatus.PROPOSED);
		Instant now = Instant.now(clock);
		if ("REJECT".equals(request.action())) {
			String reason = requireReason(request.reason());
			transaction.reject(viewer.accountId(), reason, now);
			notices.rejected(transaction, viewer.accountId(), reason);
			return;
		}
		if (transaction.getType() != TransactionType.ADJUSTMENT) {
			transaction.approve(viewer.accountId(), now);
			notices.expenseApproved(transaction, viewer.accountId());
			return;
		}
		if (!fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
		requireBalance(fund, transaction.getAmount());
		transaction.approveAndPostDecrease(viewer.accountId(), LocalDate.now(clock), now);
		notices.decreaseApproved(transaction, viewer.accountId());
	}

	private void post(FinanceViewer viewer, FinanceTransaction transaction, Fund fund,
		TransactionTransitionRequest request) {
		if (!viewer.has(Permission.FIN_03)) {
			FinanceGate.forbid("error.finance.forbidden.post");
		}
		FinanceGate.requireVersion(request.version(), transaction.getVersion(), "error.finance.version.transaction");
		requireStatus(transaction.isApprovedExpense());
		if (!fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
		LocalDate today = LocalDate.now(clock);
		long approved = transaction.getAmount();
		long actual = request.actualAmount() == null ? approved : request.actualAmount();
		FieldErrors errors = new FieldErrors();
		errors.addIf(!Inputs.validAmount(actual), "actualAmount", "validation.finance.actualAmount.range");
		LocalDate proposedOn = LocalDate.ofInstant(transaction.getCreatedAt(), ClockConfig.ZONE);
		Optional<LocalDate> spentOn = request.spentOn() == null ? Optional.of(today)
			: Inputs.date(request.spentOn()).filter(date -> !date.isAfter(today) && !date.isBefore(proposedOn));
		errors.addIf(spentOn.isEmpty(), "spentOn", "validation.finance.spentOn.range");
		long existingReceipts = vouchers.countReceipts(List.of(transaction.getId()));
		List<FinanceAttachment> receipts = vouchers.resolve(request.receiptIds(), viewer, (int) existingReceipts,
			"receiptIds", errors);
		String note = Inputs.trim(request.note());
		errors.addIf(note.codePointCount(0, note.length()) > NOTE_MAX, "note", "validation.finance.note.size");
		long threshold = clubQuery.financeSettingsOf(transaction.getClubId()).expenseReceiptThreshold();
		if (errors.isEmpty() && actual > threshold && receiptsOnChain(transaction) + receipts.size() == 0) {
			errors.add("receiptIds", "validation.finance.receiptIds.required");
		}
		errors.throwIfAny();
		long recorded = Math.min(actual, approved);
		requireBalance(fund, recorded);
		Instant now = Instant.now(clock);
		transaction.post(viewer.accountId(), recorded, actual, spentOn.orElseThrow(), note.isEmpty() ? null : note,
			now);
		vouchers.attachToTransaction(receipts, transaction.getId(), AttachmentPurpose.RECEIPT);
		notices.posted(transaction, viewer.accountId());
		if (actual > approved) {
			FinanceTransaction supplement = transactionRepository.saveAndFlush(FinanceTransaction.supplementOf(
				transaction, actual - approved, today, now));
			financeAudit.created(supplement, fund, viewer.accountId());
			notices.supplementProposed(transaction, supplement, actual - approved, viewer.accountId());
		}
	}

	private void cancel(FinanceViewer viewer, FinanceTransaction transaction, TransactionTransitionRequest request) {
		if (!viewer.canCancel(transaction)) {
			FinanceGate.forbid("error.finance.forbidden.cancel");
		}
		FinanceGate.requireVersion(request.version(), transaction.getVersion(), "error.finance.version.transaction");
		requireStatus(transaction.isApprovedExpense());
		String reason = requireReason(request.reason());
		transaction.cancel(viewer.accountId(), reason, Instant.now(clock));
		notices.cancelled(transaction, viewer.accountId(), reason);
	}

	private long receiptsOnChain(FinanceTransaction transaction) {
		List<UUID> chain = new ArrayList<>();
		Set<UUID> seen = new HashSet<>();
		FinanceTransaction current = transaction;
		while (current != null && seen.add(current.getId())) {
			chain.add(current.getId());
			UUID parentId = current.getSupplementOfId();
			current = parentId == null ? null
				: transactionRepository.findByIdIn(List.of(parentId)).stream().findFirst().orElse(null);
		}
		return vouchers.countReceipts(chain);
	}

	private void requireBalance(Fund fund, long amount) {
		fundRepository.lockById(fund.getId());
		long balance = transactionRepository.balanceOf(fund.getId());
		if (amount > balance) {
			throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS, Money.format(balance), Money.format(amount));
		}
	}

	private static String requireReason(String value) {
		String reason = Inputs.trim(value);
		if (!Inputs.lengthBetween(reason, Inputs.REASON_MIN, Inputs.REASON_MAX)) {
			new FieldErrors().add("reason", "validation.finance.reason.size").throwIfAny();
		}
		return reason;
	}

	private static void requireStatus(boolean allowed) {
		if (!allowed) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.finance.transaction.invalidTransition");
		}
	}

}
