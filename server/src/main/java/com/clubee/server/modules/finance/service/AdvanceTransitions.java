package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.finance.dto.AdvanceDetailResponse;
import com.clubee.server.modules.finance.dto.AdvanceTransitionRequest;
import com.clubee.server.modules.finance.dto.CloseAdvanceRequest;
import com.clubee.server.modules.finance.dto.SettlementLineDecisionRequest;
import com.clubee.server.modules.finance.dto.SubmitSettlementLineRequest;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceClosureKind;
import com.clubee.server.modules.finance.entity.AdvanceLine;
import com.clubee.server.modules.finance.entity.AdvanceLineStatus;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceLineRepository;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdvanceTransitions {

	private static final int LINE_TEXT_MIN = 3;

	private static final int LINE_TEXT_MAX = 200;

	private final FinanceGate gate;

	private final AdvanceService advanceService;

	private final AdvanceRepository advanceRepository;

	private final AdvanceLineRepository lineRepository;

	private final FundRepository fundRepository;

	private final FinanceTransactionRepository transactionRepository;

	private final FinanceAttachmentRepository attachmentRepository;

	private final Vouchers vouchers;

	private final AdvanceViews advanceViews;

	private final FinanceViews views;

	private final FundEvents fundEvents;

	private final FinanceAudit financeAudit;

	private final FinanceNotices notices;

	private final Clock clock;

	@Transactional
	public AdvanceDetailResponse transition(UUID clubId, UUID advanceId, UUID accountId,
		AdvanceTransitionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Advance advance = advanceService.visibleAdvance(viewer, advanceId);
		Fund fund = fundOf(advance);
		String action = request.action() == null ? "" : request.action();
		switch (action) {
			case "APPROVE", "REJECT" -> decide(viewer, advance, fund, request, "APPROVE".equals(action));
			case "DISBURSE" -> disburse(viewer, advance, fund, request);
			default -> new FieldErrors().add("action", "validation.finance.action.invalid").throwIfAny();
		}
		return advanceViews.detail(viewer, advanceRepository.saveAndFlush(advance));
	}

	@Transactional
	public AdvanceDetailResponse submitLine(UUID clubId, UUID advanceId, UUID accountId,
		SubmitSettlementLineRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Advance advance = advanceService.visibleAdvance(viewer, advanceId);
		if (!accountId.equals(advance.getRequesterId())) {
			FinanceGate.forbid("error.finance.forbidden.submitSettlement");
		}
		FinanceGate.requireVersion(request.version(), advance.getVersion(), "error.finance.version.advance");
		requireState(advance.isHeld(), "error.finance.advance.invalidTransition");
		LocalDate today = LocalDate.now(clock);
		String description = Inputs.trim(request.description());
		Optional<LocalDate> spentOn = Inputs.date(request.spentOn()).filter(date -> !date.isAfter(today));
		FieldErrors errors = new FieldErrors()
			.addIf(!Inputs.validAmount(request.amount()), "amount", "validation.finance.amount.range")
			.addIf(!Inputs.lengthBetween(description, LINE_TEXT_MIN, LINE_TEXT_MAX), "description",
				"validation.finance.lineDescription.size")
			.addIf(spentOn.isEmpty(), "spentOn", "validation.finance.lineSpentOn.invalid")
			.addIf(request.attachmentIds() == null || request.attachmentIds().isEmpty(), "attachmentIds",
				"validation.finance.lineAttachments.required");
		List<FinanceAttachment> attachments = vouchers.resolve(request.attachmentIds(), viewer, 0, "attachmentIds",
			errors);
		errors.throwIfAny();
		AdvanceLine line = lineRepository.saveAndFlush(AdvanceLine.submit(advance, request.amount(), description,
			spentOn.orElseThrow(), Instant.now(clock)));
		for (FinanceAttachment attachment : attachments) {
			attachment.attachToLine(line.getId());
			attachmentRepository.saveAndFlush(attachment);
		}
		advance.lineSubmitted();
		notices.lineSubmitted(advance, line, accountId);
		return advanceViews.detail(viewer, advanceRepository.saveAndFlush(advance));
	}

	@Transactional
	public AdvanceDetailResponse decideLine(UUID clubId, UUID advanceId, UUID lineId, UUID accountId,
		SettlementLineDecisionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Advance advance = advanceOf(viewer, advanceId);
		requireLedger(viewer);
		AdvanceLine line = lineRepository.findByIdAndAdvanceId(lineId, advance.getId())
			.orElseThrow(() -> new BusinessException(ErrorCode.LINE_NOT_FOUND));
		FinanceGate.requireVersion(request.version(), advance.getVersion(), "error.finance.version.advance");
		requireState(advance.isHeld() && line.isSubmitted(), "error.finance.advance.lineDecided");
		boolean confirms = "CONFIRM".equals(request.action());
		if (!confirms && !"RETURN".equals(request.action())) {
			new FieldErrors().add("action", "validation.finance.decision.invalid").throwIfAny();
		}
		String note = Inputs.trim(request.note());
		new FieldErrors().addIf(!confirms && !Inputs.lengthBetween(note, Inputs.REASON_MIN, Inputs.REASON_MAX), "note",
			"validation.finance.returnNote.size").throwIfAny();
		requireState(!confirms || advance.getConfirmedAmount() + line.getAmount() - advance.getAmount()
			<= Inputs.MAX_AMOUNT, "error.finance.advance.topUpTooLarge");
		Instant now = Instant.now(clock);
		if (confirms) {
			line.confirm(accountId, now);
			advance.lineConfirmed(line.getAmount());
		}
		else {
			line.returnWith(note, accountId, now);
			advance.lineReturned();
		}
		lineRepository.saveAndFlush(line);
		notices.lineDecided(advance, line, confirms, note, accountId);
		return advanceViews.detail(viewer, advanceRepository.saveAndFlush(advance));
	}

	@Transactional
	public AdvanceDetailResponse close(UUID clubId, UUID advanceId, UUID accountId, CloseAdvanceRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Advance advance = advanceOf(viewer, advanceId);
		requireLedger(viewer);
		FinanceGate.requireVersion(request.version(), advance.getVersion(), "error.finance.version.advance");
		requireState(advance.isHeld(), "error.finance.advance.invalidTransition");
		if (advance.getPendingLines() > 0) {
			throw new BusinessException(ErrorCode.ADVANCE_HAS_PENDING_LINES, String.valueOf(advance.getPendingLines()));
		}
		Fund fund = fundOf(advance);
		if (!fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
		long difference = advance.difference();
		LocalDate today = LocalDate.now(clock);
		LocalDate refundOn = today;
		if (difference > 0) {
			Optional<LocalDate> parsed = request.refundOn() == null || request.refundOn().isBlank() ? Optional.of(today)
				: Inputs.date(request.refundOn());
			Optional<LocalDate> valid = parsed.filter(date -> !date.isAfter(today)
				&& (advance.getDisbursedOn() == null || !date.isBefore(advance.getDisbursedOn())));
			new FieldErrors().addIf(valid.isEmpty(), "refundOn", "validation.finance.refundOn.range").throwIfAny();
			refundOn = valid.orElseThrow();
		}
		Instant now = Instant.now(clock);
		String label = advance.getPurpose() + " (" + views.person(advance.getRequesterId()).fullName() + ")";
		UUID transactionId = null;
		AdvanceClosureKind kind = AdvanceClosureKind.EXACT;
		if (difference > 0) {
			FinanceTransaction disbursement = transactionRepository
				.findByIdAndClubId(advance.getDisbursementTxId(), advance.getClubId())
				.orElseThrow();
			FinanceTransaction refund = transactionRepository.saveAndFlush(FinanceTransaction.advanceRefund(fund,
				advance, disbursement, difference, "Hoàn tạm ứng: " + label, accountId, refundOn, now));
			financeAudit.created(refund, fund, accountId);
			transactionId = refund.getId();
			kind = AdvanceClosureKind.REFUND;
		}
		else if (difference < 0) {
			FinanceTransaction topUp = transactionRepository.saveAndFlush(FinanceTransaction.advanceTopUp(fund,
				advance, -difference, "Chi bổ sung tạm ứng: " + label, today, now));
			financeAudit.created(topUp, fund, accountId);
			notices.topUpProposed(advance, topUp, fund, accountId);
			transactionId = topUp.getId();
			attachConfirmedVouchers(advance, transactionId);
			kind = AdvanceClosureKind.TOP_UP;
		}
		advance.close(kind, Math.abs(difference), transactionId, accountId, now);
		notices.advanceSettled(advance, difference, accountId);
		return advanceViews.detail(viewer, advanceRepository.saveAndFlush(advance));
	}

	private void decide(FinanceViewer viewer, Advance advance, Fund fund, AdvanceTransitionRequest request,
		boolean approves) {
		if (!viewer.canApprove(fund, Permission.FIN_08)) {
			FinanceGate.forbid("error.finance.forbidden.approveAdvance");
		}
		if (viewer.accountId().equals(advance.getRequesterId())) {
			throw new BusinessException(ErrorCode.SELF_APPROVAL).withDetail("error.finance.forbidden.selfApproveAdvance");
		}
		FinanceGate.requireVersion(request.version(), advance.getVersion(), "error.finance.version.advance");
		requireState(advance.getStatus() == AdvanceStatus.PROPOSED, "error.finance.advance.invalidTransition");
		if (approves && !fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
		Instant now = Instant.now(clock);
		if (approves) {
			advance.approve(viewer.accountId(), now);
			notices.advanceApproved(advance, fund, viewer.accountId());
			return;
		}
		String reason = Inputs.trim(request.reason());
		new FieldErrors().addIf(!Inputs.lengthBetween(reason, Inputs.REASON_MIN, Inputs.REASON_MAX), "reason",
			"validation.finance.reason.size").throwIfAny();
		advance.reject(viewer.accountId(), reason, now);
		notices.advanceRejected(advance, viewer.accountId(), reason);
	}

	private void disburse(FinanceViewer viewer, Advance advance, Fund fund, AdvanceTransitionRequest request) {
		if (!viewer.has(Permission.FIN_09)) {
			FinanceGate.forbid("error.finance.forbidden.disburse");
		}
		FinanceGate.requireVersion(request.version(), advance.getVersion(), "error.finance.version.advance");
		requireState(advance.getStatus() == AdvanceStatus.APPROVED, "error.finance.advance.invalidTransition");
		if (!fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
		fundRepository.lockById(fund.getId());
		long balance = transactionRepository.balanceOf(fund.getId());
		if (advance.getAmount() > balance) {
			throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE, fundEvents.nameOf(fund),
				Money.format(balance), Money.format(advance.getAmount()));
		}
		LocalDate today = LocalDate.now(clock);
		Optional<LocalDate> disbursedOn = (request.disbursedOn() == null || request.disbursedOn().isBlank()
			? Optional.of(today) : Inputs.date(request.disbursedOn())).filter(date -> !date.isAfter(today));
		new FieldErrors().addIf(disbursedOn.isEmpty(), "disbursedOn", "validation.finance.disbursedOn.invalid")
			.throwIfAny();
		String description = "Tạm ứng: " + advance.getPurpose() + " ("
			+ views.person(advance.getRequesterId()).fullName() + ")";
		FinanceTransaction disbursement = transactionRepository.saveAndFlush(FinanceTransaction.advanceDisbursement(
			fund, advance, description, viewer.accountId(), disbursedOn.orElseThrow(), Instant.now(clock)));
		financeAudit.created(disbursement, fund, viewer.accountId());
		advance.disburse(viewer.accountId(), disbursedOn.orElseThrow(), disbursement.getId());
		notices.advanceDisbursed(advance, viewer.accountId());
	}

	private void attachConfirmedVouchers(Advance advance, UUID transactionId) {
		List<UUID> confirmed = lineRepository.findByAdvanceId(advance.getId()).stream()
			.filter(line -> line.getStatus() == AdvanceLineStatus.CONFIRMED)
			.map(AdvanceLine::getId)
			.toList();
		if (confirmed.isEmpty()) {
			return;
		}
		for (FinanceAttachment attachment : attachmentRepository.findByAdvanceLineIdIn(confirmed)) {
			attachment.backTransaction(transactionId);
			attachmentRepository.saveAndFlush(attachment);
		}
	}

	private Advance advanceOf(FinanceViewer viewer, UUID advanceId) {
		return advanceRepository.findByIdAndClubId(advanceId, viewer.clubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.ADVANCE_NOT_FOUND));
	}

	private Fund fundOf(Advance advance) {
		return fundRepository.findByIdAndClubId(advance.getFundId(), advance.getClubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.ADVANCE_NOT_FOUND));
	}

	private static void requireLedger(FinanceViewer viewer) {
		if (!viewer.has(Permission.FIN_09)) {
			FinanceGate.forbid("error.finance.forbidden.settleAdvance");
		}
	}

	private static void requireState(boolean allowed, String detailKey) {
		if (!allowed) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail(detailKey);
		}
	}

}
