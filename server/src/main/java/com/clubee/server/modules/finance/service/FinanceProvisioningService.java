package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.api.FinanceProvisioning;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceClosureKind;
import com.clubee.server.modules.finance.entity.AdvanceLine;
import com.clubee.server.modules.finance.entity.AdvanceLineStatus;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.DuesPayment;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.repository.AdvanceLineRepository;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.DuesPaymentRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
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
class FinanceProvisioningService implements FinanceProvisioning {

	private final FundRepository fundRepository;
    private final com.clubee.server.common.security.ClubMutationLock locks;

	private final FinanceTransactionRepository txRepository;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final DuesPaymentRepository paymentRepository;

	private final AdvanceRepository advanceRepository;

	private final AdvanceLineRepository advanceLineRepository;

	@Override
	@Transactional
	public UUID ensureGeneralFund(UUID clubId) {
        locks.acquire(clubId);
		return fundRepository.findByClubIdAndKind(clubId, FundKind.GENERAL)
			.orElseGet(() -> fundRepository.saveAndFlush(Fund.general(clubId)))
			.getId();
	}

	@Override
	@Transactional
	public UUID ensureEventFund(UUID clubId, UUID eventId, UUID settledBy, Instant settledAt) {
		Fund fund = fundRepository.findByEventId(eventId)
			.orElseGet(() -> fundRepository.saveAndFlush(Fund.event(clubId, eventId)));
		if (settledBy != null && settledAt != null && fund.isOpen()) {
			fund.settle(settledBy, settledAt);
			fundRepository.saveAndFlush(fund);
		}
		return fund.getId();
	}

	@Override
	@Transactional
	public UUID addIncomeIfMissing(UUID fundId, long amount, String category, String description, LocalDate occurredOn,
		UUID actorId, Instant at) {
		Optional<FinanceTransaction> existing = findByFundAndDescription(fundId, description);
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Fund fund = requireFund(fundId);
		FinanceTransaction tx = FinanceTransaction.income(fund, amount, FinanceCategory.valueOf(category), description,
			occurredOn, actorId, at);
		return txRepository.saveAndFlush(tx).getId();
	}

	@Override
	@Transactional
	public UUID addExpenseIfMissing(UUID fundId, long amount, Long actualAmount, String category, String description,
		String status, UUID proposerId, UUID approverId, UUID posterId, LocalDate occurredOn, Instant at,
		String noteOrReason, boolean createSupplementIfOver) {
		Optional<FinanceTransaction> existing = findByFundAndDescription(fundId, description);
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Fund fund = requireFund(fundId);
		FinanceTransaction tx = FinanceTransaction.expenseProposal(fund, amount, FinanceCategory.valueOf(category),
			description, proposerId, occurredOn, at);
		TransactionStatus target = TransactionStatus.valueOf(status);
		switch (target) {
			case APPROVED -> tx.approve(approverId, at);
			case POSTED -> {
				tx.approve(approverId, at.minusSeconds(3600));
				long actual = actualAmount != null ? actualAmount : amount;
				long recorded = Math.min(amount, actual);
				tx.post(posterId, recorded, actual, occurredOn, noteOrReason, at);
			}
			case REJECTED -> tx.reject(approverId, noteOrReason, at);
			case WITHDRAWN -> tx.withdraw();
			case CANCELLED -> tx.cancel(approverId, noteOrReason, at);
			case PROPOSED -> {
			}
		}
		FinanceTransaction saved = txRepository.saveAndFlush(tx);
		if (createSupplementIfOver && target == TransactionStatus.POSTED && actualAmount != null
			&& actualAmount > amount) {
			txRepository.saveAndFlush(FinanceTransaction.supplementOf(saved, actualAmount - amount, occurredOn, at));
		}
		return saved.getId();
	}

	@Override
	@Transactional
	public UUID addTransferIfMissing(UUID sourceFundId, UUID targetFundId, long amount, String description,
		LocalDate occurredOn, UUID actorId, Instant at) {
		Optional<FinanceTransaction> existing = findByFundAndDescription(sourceFundId, description);
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Fund source = requireFund(sourceFundId);
		Fund target = requireFund(targetFundId);
		FinanceTransaction tx = FinanceTransaction.transfer(source, target, amount, description, actorId, occurredOn, at);
		return txRepository.saveAndFlush(tx).getId();
	}

	@Override
	@Transactional
	public UUID createDuesCampaignIfMissing(UUID clubId, String name, long amount, LocalDate dueOn, UUID openedBy,
		Instant openedAt, UUID closedBy, Instant closedAt) {
		Optional<DuesCampaign> existing = campaignRepository.findByClubId(clubId).stream()
			.filter(c -> c.getName().equalsIgnoreCase(name))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		DuesCampaign campaign = DuesCampaign.open(clubId, name, amount, dueOn, openedBy, openedAt);
		if (closedBy != null && closedAt != null) {
			campaign.close(closedBy, closedAt);
		}
		return campaignRepository.saveAndFlush(campaign).getId();
	}

	@Override
	@Transactional
	public void addDuesItemIfMissing(SeedDuesItem spec) {
		boolean exists = itemRepository.findByCampaignId(spec.campaignId()).stream()
			.anyMatch(item -> item.getAccountId().equals(spec.accountId()));
		if (exists) {
			return;
		}
		DuesCampaign campaign = campaignRepository.findByIdAndClubId(spec.campaignId(), spec.clubId())
			.orElseThrow(() -> new IllegalStateException("Missing dues campaign: " + spec.campaignId()));
		DuesItem item = DuesItem.snapshot(campaign, spec.membershipId(), spec.accountId(), spec.memberName(),
			spec.departmentName());
		if (spec.exemptionKind() != null) {
			item.exempt(DuesExemptionKind.valueOf(spec.exemptionKind()), spec.reducedAmount(), campaign.getAmount(),
				spec.exemptionReason(), spec.exemptionBy(), spec.exemptionAt());
		}
		item = itemRepository.saveAndFlush(item);
		if (spec.paidAmount() > 0 && item.getAmountDue() > 0) {
			long toPay = Math.min(spec.paidAmount(), item.getAmountDue());
			Fund general = requireFund(spec.generalFundId());
			String txDesc = "Thu quỹ (" + campaign.getName() + ") – " + spec.memberName();
			FinanceTransaction tx = txRepository.saveAndFlush(FinanceTransaction.income(
				general, toPay, FinanceCategory.MEMBER_DUES, txDesc, spec.paidOn(), spec.confirmedBy(),
				spec.confirmedAt()));
			item.recordPayment(toPay);
			itemRepository.saveAndFlush(item);
			paymentRepository.saveAndFlush(
				DuesPayment.of(item, toPay, spec.paidOn(), spec.confirmedBy(), spec.confirmedAt(), tx.getId()));
		}
	}

	@Override
	@Transactional
	public void addAdvanceIfMissing(SeedAdvance spec) {
		boolean exists = advanceRepository.findByFundId(spec.fundId()).stream()
			.anyMatch(a -> a.getPurpose().equalsIgnoreCase(spec.purpose()));
		if (exists) {
			return;
		}
		Fund fund = requireFund(spec.fundId());
		Advance advance = Advance.propose(fund, spec.requesterId(), spec.amount(), spec.purpose(),
			FinanceCategory.valueOf(spec.category()), spec.settleBy());
		AdvanceStatus target = AdvanceStatus.valueOf(spec.status());
		if (target == AdvanceStatus.PROPOSED) {
			advanceRepository.saveAndFlush(advance);
			return;
		}
		if (target == AdvanceStatus.REJECTED) {
			advance.reject(spec.approverId(), spec.rejectionReason(), spec.decidedAt());
			advanceRepository.saveAndFlush(advance);
			return;
		}
		advance.approve(spec.approverId(), spec.decidedAt());
		if (target == AdvanceStatus.APPROVED) {
			advanceRepository.saveAndFlush(advance);
			return;
		}
		advance = advanceRepository.saveAndFlush(advance);
		Instant disburseAt = spec.decidedAt().plusSeconds(3600);
		FinanceTransaction disburseTx = txRepository.saveAndFlush(FinanceTransaction.advanceDisbursement(
			fund, advance, "Chi tạm ứng: " + spec.purpose(), spec.disbursedBy(), spec.disbursedOn(), disburseAt));
		advance.disburse(spec.disbursedBy(), spec.disbursedOn(), disburseTx.getId());
		advance = advanceRepository.saveAndFlush(advance);

		if (spec.lines() != null) {
			for (SeedAdvanceLine lineSpec : spec.lines()) {
				AdvanceLine line = AdvanceLine.submit(advance, lineSpec.amount(), lineSpec.description(),
					lineSpec.spentOn(), lineSpec.submittedAt());
				advance.lineSubmitted();
				AdvanceLineStatus lineStatus = AdvanceLineStatus.valueOf(lineSpec.status());
				if (lineStatus == AdvanceLineStatus.CONFIRMED) {
					line.confirm(lineSpec.decidedBy(), lineSpec.decidedAt());
					advance.lineConfirmed(lineSpec.amount());
				}
				else if (lineStatus == AdvanceLineStatus.RETURNED) {
					line.returnWith(lineSpec.returnNote(), lineSpec.decidedBy(), lineSpec.decidedAt());
					advance.lineReturned();
				}
				advanceLineRepository.saveAndFlush(line);
			}
		}

		if (target == AdvanceStatus.SETTLED) {
			AdvanceClosureKind kind = AdvanceClosureKind.valueOf(spec.closureKind());
			long diff = Math.abs(advance.difference());
			UUID closureTxId = null;
			if (kind == AdvanceClosureKind.REFUND) {
				FinanceTransaction refundTx = txRepository.saveAndFlush(FinanceTransaction.advanceRefund(
					fund, advance, disburseTx, diff, "Hoàn tạm ứng: " + spec.purpose(), spec.closedBy(),
					spec.disbursedOn().plusDays(5), spec.closedAt()));
				closureTxId = refundTx.getId();
			}
			else if (kind == AdvanceClosureKind.TOP_UP) {
				FinanceTransaction topUpTx = txRepository.saveAndFlush(FinanceTransaction.advanceTopUp(
					fund, advance, diff, "Chi bù tạm ứng: " + spec.purpose(),
					spec.disbursedOn().plusDays(5), spec.closedAt()));
				closureTxId = topUpTx.getId();
			}
			advance.close(kind, kind == AdvanceClosureKind.EXACT ? 0L : diff, closureTxId, spec.closedBy(),
				spec.closedAt());
		}
		advanceRepository.saveAndFlush(advance);
	}

	private Fund requireFund(UUID fundId) {
		var fund = fundRepository.findByIdIn(List.of(fundId)).stream()
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("Missing fund: " + fundId));
        locks.acquire(fund.getClubId());
        return fund;
	}

	private Optional<FinanceTransaction> findByFundAndDescription(UUID fundId, String description) {
		return txRepository.findAll((root, query, cb) -> cb.and(
			cb.equal(root.get("fundId"), fundId),
			cb.equal(root.get("description"), description))).stream().findFirst();
	}

}
