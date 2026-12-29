package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.finance.dto.CloseDuesCampaignRequest;
import com.clubee.server.modules.finance.dto.DuesCampaignDetailResponse;
import com.clubee.server.modules.finance.dto.DuesItemResponse;
import com.clubee.server.modules.finance.dto.OpenDuesRequest;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.RecordDuesPaymentRequest;
import com.clubee.server.modules.finance.dto.SetDuesExemptionRequest;
import com.clubee.server.modules.finance.dto.UpdateDuesCampaignRequest;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.DuesPayment;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.DuesPaymentRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DuesCommands {

	private static final int NAME_MIN = 3;

	private static final int NAME_MAX = 100;

	private static final int DESCRIPTION_MAX = 200;

	private static final String NONE = "NONE";

	private final FinanceGate gate;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final DuesPaymentRepository paymentRepository;

	private final FinanceTransactionRepository transactionRepository;

	private final GeneralFunds generalFunds;

	private final DuesViews duesViews;

	private final FinanceViews views;

	private final MembershipQuery membershipQuery;

	private final MemberDepartments departments;

	private final FinanceAudit financeAudit;

	private final FinanceNotices notices;

	private final Clock clock;

	@Transactional
	public DuesCampaignDetailResponse open(UUID clubId, UUID accountId, OpenDuesRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		DuesService.requireView(viewer);
		requireManage(viewer);
		LocalDate today = LocalDate.now(clock);
		Map<UUID, MembershipView> members = membershipQuery.findByStatuses(clubId, DuesService.DUES_STATUSES).stream()
			.collect(Collectors.toMap(MembershipView::accountId, Function.identity(), (first, second) -> first));
		FieldErrors errors = new FieldErrors();
		String name = Inputs.trim(request.name());
		errors.addIf(!Inputs.lengthBetween(name, NAME_MIN, NAME_MAX), "name", "validation.finance.dues.name.size");
		boolean amountValid = Inputs.validAmount(request.amount());
		errors.addIf(!amountValid, "amount", "validation.finance.dues.amount.range");
		Optional<LocalDate> dueOn = Inputs.date(request.dueOn()).filter(date -> !date.isBefore(today));
		errors.addIf(dueOn.isEmpty(), "dueOn", "validation.finance.dues.dueOn.invalid");
		long fullAmount = amountValid ? request.amount() : Long.MAX_VALUE;
		Map<UUID, OpenDuesRequest.Exemption> chosen = new HashMap<>();
		List<OpenDuesRequest.Exemption> exemptions = request.exemptions() == null ? List.of() : request.exemptions();
		for (int index = 0; index < exemptions.size(); index++) {
			OpenDuesRequest.Exemption exemption = exemptions.get(index);
			String prefix = "exemptions[" + index + "].";
			if (exemption == null) {
				errors.add("exemptions", "validation.finance.dues.exemptions.invalid");
				continue;
			}
			Optional<UUID> userId = Inputs.uuid(exemption.userId()).filter(members::containsKey);
			if (userId.isEmpty() || chosen.containsKey(userId.get())) {
				errors.add(prefix + "userId", "validation.finance.dues.userId.invalid");
			}
			else {
				chosen.put(userId.get(), exemption);
			}
			exemptionErrors(errors, prefix, exemption.kind(), exemption.amount(), exemption.reason(), fullAmount);
		}
		errors.throwIfAny();
		Instant now = clock.instant();
		DuesCampaign campaign = campaignRepository.saveAndFlush(
			DuesCampaign.open(clubId, name, request.amount(), dueOn.orElseThrow(), accountId, now));
		Map<UUID, PersonRefResponse> names = views.people(members.keySet());
		Map<UUID, String> departmentNames = departments.namesOf(clubId, members.keySet());
		List<DuesItem> items = members.values().stream().map(member -> {
			DuesItem item = DuesItem.snapshot(campaign, member.id(), member.accountId(),
				names.get(member.accountId()).fullName(), departmentNames.get(member.accountId()));
			OpenDuesRequest.Exemption exemption = chosen.get(member.accountId());
			if (exemption != null) {
				item.exempt(DuesExemptionKind.valueOf(exemption.kind()), exemption.amount(), campaign.getAmount(),
					Inputs.trim(exemption.reason()), accountId, now);
			}
			return item;
		}).toList();
		itemRepository.saveAll(items);
		itemRepository.flush();
		notices.duesOpened(campaign, items, accountId);
		return duesViews.detail(viewer, campaign);
	}

	@Transactional
	public DuesCampaignDetailResponse update(UUID clubId, UUID campaignId, UUID accountId,
		UpdateDuesCampaignRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		DuesService.requireView(viewer);
		DuesCampaign campaign = lockCampaign(campaignId, clubId, ErrorCode.CAMPAIGN_NOT_FOUND);
		requireManage(viewer);
		FinanceGate.requireVersion(request.version(), campaign.getVersion(), "error.finance.version.duesCampaign");
		requireOpen(campaign);
		List<DuesItem> items = itemRepository.findByCampaignId(campaign.getId());
		boolean amountChanges = request.amount() != null && request.amount() != campaign.getAmount();
		if (amountChanges && items.stream().anyMatch(item -> item.getPaidAmount() > 0)) {
			throw new BusinessException(ErrorCode.HAS_PAYMENTS);
		}
		FieldErrors errors = new FieldErrors();
		String name = request.name() == null ? null : Inputs.trim(request.name());
		errors.addIf(name != null && !Inputs.lengthBetween(name, NAME_MIN, NAME_MAX), "name",
			"validation.finance.dues.name.size");
		Optional<LocalDate> dueOn = Inputs.date(request.dueOn());
		boolean dueChanges = request.dueOn() != null && !dueOn.map(campaign.getDueOn()::equals).orElse(false);
		errors.addIf(dueChanges && dueOn.filter(date -> !date.isBefore(LocalDate.now(clock))).isEmpty(), "dueOn",
			"validation.finance.dues.dueOn.invalid");
		if (amountChanges && !Inputs.validAmount(request.amount())) {
			errors.add("amount", "validation.finance.dues.amount.range");
		}
		else if (amountChanges && items.stream().anyMatch(item -> item.getExemptionKind() == DuesExemptionKind.REDUCED
			&& item.getAmountDue() >= request.amount())) {
			errors.add("amount", "validation.finance.dues.amount.belowReduced");
		}
		errors.throwIfAny();
		if (name != null) {
			campaign.rename(name);
		}
		if (dueChanges) {
			campaign.reschedule(dueOn.orElseThrow());
			itemRepository.clearReminders(campaign.getId());
		}
		if (amountChanges) {
			campaign.changeAmount(request.amount());
			items.forEach(item -> item.followCampaignAmount(request.amount()));
		}
		campaignRepository.saveAndFlush(campaign);
		return duesViews.detail(viewer, campaign);
	}

	@Transactional
	public DuesItemResponse setExemption(UUID clubId, UUID campaignId, UUID itemId, UUID accountId,
		SetDuesExemptionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		DuesService.requireView(viewer);
		DuesCampaign campaign = lockCampaign(campaignId, clubId, ErrorCode.ITEM_NOT_FOUND);
		DuesItem item = itemOf(campaign, itemId);
		requireCollect(viewer);
		FinanceGate.requireVersion(request.version(), item.getVersion(), "error.finance.version.duesItem");
		requireOpen(campaign);
		boolean clears = NONE.equals(request.kind());
		if (!clears) {
			FieldErrors errors = new FieldErrors();
			exemptionErrors(errors, "", request.kind(), request.amount(), request.reason(), campaign.getAmount());
			errors.throwIfAny();
		}
		DuesExemptionKind kind = clears ? null : DuesExemptionKind.valueOf(request.kind());
		long due = DuesItem.dueAfter(kind, request.amount(), campaign.getAmount());
		if (due < item.getPaidAmount()) {
			throw new BusinessException(ErrorCode.BELOW_PAID, item.getMemberName(), Money.format(item.getPaidAmount()));
		}
		if (clears) {
			item.clearExemption(campaign.getAmount());
		}
		else {
			item.exempt(kind, request.amount(), campaign.getAmount(), Inputs.trim(request.reason()), accountId,
				clock.instant());
		}
		return duesViews.item(itemRepository.saveAndFlush(item));
	}

	@Transactional
	public DuesItemResponse recordPayment(UUID clubId, UUID campaignId, UUID itemId, UUID accountId,
		RecordDuesPaymentRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		DuesService.requireView(viewer);
		DuesCampaign campaign = lockCampaign(campaignId, clubId, ErrorCode.ITEM_NOT_FOUND);
		DuesItem item = itemOf(campaign, itemId);
		requireCollect(viewer);
		FinanceGate.requireVersion(request.version(), item.getVersion(), "error.finance.version.duesItem");
		requireOpen(campaign);
		long owed = item.owed();
		if (owed == 0) {
			throw new BusinessException(ErrorCode.ALREADY_PAID, item.getMemberName());
		}
		LocalDate today = LocalDate.now(clock);
		Optional<LocalDate> paidOn = Inputs.date(request.paidOn()).filter(date -> !date.isAfter(today));
		new FieldErrors()
			.addIf(!Inputs.validAmount(request.amount()) || request.amount() > owed, "amount",
				"validation.finance.dues.paymentAmount.range")
			.addIf(paidOn.isEmpty(), "paidOn", "validation.finance.dues.paidOn.invalid")
			.throwIfAny();
		Instant now = clock.instant();
		Fund fund = generalFunds.ensure(clubId);
		FinanceTransaction income = transactionRepository.saveAndFlush(FinanceTransaction.income(fund,
			request.amount(), FinanceCategory.MEMBER_DUES, describe(campaign, item), paidOn.orElseThrow(), accountId,
			now));
		financeAudit.created(income, fund, accountId);
		item.recordPayment(request.amount());
		DuesItem saved = itemRepository.saveAndFlush(item);
		notices.duesPaid(campaign, saved, request.amount(), accountId);
		paymentRepository.saveAndFlush(
			DuesPayment.of(saved, request.amount(), paidOn.orElseThrow(), accountId, now, income.getId()));
		return duesViews.item(saved);
	}

	@Transactional
	public DuesCampaignDetailResponse close(UUID clubId, UUID campaignId, UUID accountId,
		CloseDuesCampaignRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		DuesService.requireView(viewer);
		DuesCampaign campaign = lockCampaign(campaignId, clubId, ErrorCode.CAMPAIGN_NOT_FOUND);
		requireManage(viewer);
		FinanceGate.requireVersion(request.version(), campaign.getVersion(), "error.finance.version.duesCampaign");
		requireOpen(campaign);
		campaign.close(accountId, clock.instant());
		return duesViews.detail(viewer, campaignRepository.saveAndFlush(campaign));
	}

	private DuesCampaign lockCampaign(UUID campaignId, UUID clubId, ErrorCode notFound) {
		return campaignRepository.lockByIdAndClubId(campaignId, clubId)
			.orElseThrow(() -> new BusinessException(notFound));
	}

	private DuesItem itemOf(DuesCampaign campaign, UUID itemId) {
		return itemRepository.findByIdAndCampaignId(itemId, campaign.getId())
			.orElseThrow(() -> new BusinessException(ErrorCode.ITEM_NOT_FOUND));
	}

	private static void requireManage(FinanceViewer viewer) {
		if (!viewer.has(Permission.FIN_10)) {
			FinanceGate.forbid("error.finance.forbidden.manageDues");
		}
	}

	private static void requireCollect(FinanceViewer viewer) {
		if (!viewer.has(Permission.FIN_11)) {
			FinanceGate.forbid("error.finance.forbidden.collectDues");
		}
	}

	private static void requireOpen(DuesCampaign campaign) {
		if (!campaign.isOpen()) {
			throw new BusinessException(ErrorCode.CAMPAIGN_CLOSED);
		}
	}

	private static void exemptionErrors(FieldErrors errors, String prefix, String kind, Long amount, String reason,
		long fullAmount) {
		Optional<DuesExemptionKind> parsed = Inputs.enumOf(DuesExemptionKind.class, kind);
		errors.addIf(parsed.isEmpty(), prefix + "kind", "validation.finance.dues.kind.invalid");
		errors.addIf(!Inputs.lengthBetween(Inputs.trim(reason), Inputs.REASON_MIN, Inputs.REASON_MAX),
			prefix + "reason", "validation.finance.dues.reason.size");
		boolean reduced = parsed.filter(DuesExemptionKind.REDUCED::equals).isPresent();
		errors.addIf(reduced && (!Inputs.validAmount(amount) || amount >= fullAmount), prefix + "amount",
			"validation.finance.dues.reducedAmount.range");
	}

	private static String describe(DuesCampaign campaign, DuesItem item) {
		String description = "Đóng quỹ " + campaign.getName() + ": " + item.getMemberName();
		if (description.codePointCount(0, description.length()) <= DESCRIPTION_MAX) {
			return description;
		}
		return description.substring(0, description.offsetByCodePoints(0, DESCRIPTION_MAX));
	}

}
