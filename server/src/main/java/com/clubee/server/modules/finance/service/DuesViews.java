package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.dto.DuesCampaignDetailResponse;
import com.clubee.server.modules.finance.dto.DuesCampaignSummaryResponse;
import com.clubee.server.modules.finance.dto.DuesExemptionResponse;
import com.clubee.server.modules.finance.dto.DuesItemResponse;
import com.clubee.server.modules.finance.dto.DuesPaymentResponse;
import com.clubee.server.modules.finance.dto.MyDuesItemResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.DuesPayment;
import com.clubee.server.modules.finance.repository.DuesCampaignTotals;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.DuesPaymentRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DuesViews {

	private final DuesItemRepository itemRepository;

	private final DuesPaymentRepository paymentRepository;

	private final FinanceViews views;

	static List<String> campaignActions(FinanceViewer viewer, DuesCampaign campaign, boolean hasPayments) {
		List<String> actions = new ArrayList<>();
		if (!campaign.isOpen() || viewer.club().dissolved()) {
			return actions;
		}
		boolean manages = viewer.has(Permission.FIN_10);
		boolean collects = viewer.has(Permission.FIN_11);
		if (manages) {
			actions.add("EDIT");
		}
		if (manages && !hasPayments) {
			actions.add("EDIT_AMOUNT");
		}
		if (collects) {
			actions.add("SET_EXEMPTION");
			actions.add("RECORD_PAYMENT");
		}
		if (manages) {
			actions.add("CLOSE");
		}
		return actions;
	}

	List<DuesCampaignSummaryResponse> summaries(List<DuesCampaign> campaigns) {
		Map<UUID, DuesCampaignTotals> totals = totalsOf(campaigns);
		return campaigns.stream().map(campaign -> summary(campaign, totals.get(campaign.getId()))).toList();
	}

	DuesCampaignDetailResponse detail(FinanceViewer viewer, DuesCampaign campaign) {
		DuesCampaignTotals totals = totalsOf(List.of(campaign)).get(campaign.getId());
		Map<UUID, PersonRefResponse> people = views.people(
			Stream.of(campaign.getOpenedBy(), campaign.getClosedBy()).toList());
		boolean hasPayments = totals.collectedAmount() > 0;
		return new DuesCampaignDetailResponse(campaign.getId(), campaign.getName(), campaign.getAmount(),
			campaign.getDueOn(), campaign.getStatus(), totals.memberCount(), totals.settledCount(),
			totals.expectedAmount(), totals.collectedAmount(), campaign.getOpenedAt(), campaign.getClosedAt(),
			people.get(campaign.getOpenedBy()),
			campaign.getClosedBy() == null ? null : people.get(campaign.getClosedBy()), hasPayments,
			campaignActions(viewer, campaign, hasPayments), campaign.getVersion());
	}

	List<DuesItemResponse> items(List<DuesItem> items) {
		Map<UUID, List<DuesPayment>> payments = paymentsOf(items);
		Map<UUID, PersonRefResponse> people = peopleOf(items, payments);
		return items.stream()
			.map(item -> item(item, payments.getOrDefault(item.getId(), List.of()), people))
			.toList();
	}

	DuesItemResponse item(DuesItem item) {
		return items(List.of(item)).getFirst();
	}

	List<MyDuesItemResponse> mine(List<DuesItem> items, Map<UUID, DuesCampaign> campaigns,
		Map<UUID, String> clubNames, LocalDate today) {
		Map<UUID, List<DuesPayment>> payments = paymentsOf(items);
		Map<UUID, PersonRefResponse> people = views.people(payments.values().stream()
			.flatMap(List::stream)
			.map(DuesPayment::getConfirmedBy)
			.toList());
		return items.stream().map(item -> {
			DuesCampaign campaign = campaigns.get(item.getCampaignId());
			long remaining = item.owed();
			MyDuesItemResponse.Campaign campaignRef = new MyDuesItemResponse.Campaign(campaign.getId(),
				campaign.getClubId(), clubNames.getOrDefault(campaign.getClubId(), ""), campaign.getName(),
				campaign.getAmount(), campaign.getDueOn(), campaign.getStatus());
			MyDuesItemResponse.Exemption exemption = item.getExemptionKind() == null ? null
				: new MyDuesItemResponse.Exemption(item.getExemptionKind(), item.getExemptionReason());
			boolean overdue = campaign.isOpen() && remaining > 0 && campaign.getDueOn().isBefore(today);
			return new MyDuesItemResponse(item.getId(), campaignRef, item.getAmountDue(), item.getPaidAmount(),
				remaining, item.status(), overdue, exemption,
				paymentResponses(payments.getOrDefault(item.getId(), List.of()), people));
		}).toList();
	}

	private DuesItemResponse item(DuesItem item, List<DuesPayment> payments, Map<UUID, PersonRefResponse> people) {
		DuesExemptionResponse exemption = item.getExemptionKind() == null ? null
			: new DuesExemptionResponse(item.getExemptionKind(), item.getExemptionReason(),
				people.get(item.getExemptionBy()), item.getExemptionAt());
		return new DuesItemResponse(item.getId(), new PersonRefResponse(item.getAccountId(), item.getMemberName()),
			item.getDepartmentName(), item.getAmountDue(), item.getPaidAmount(), item.status(), exemption,
			paymentResponses(payments, people), item.getVersion());
	}

	private static List<DuesPaymentResponse> paymentResponses(List<DuesPayment> payments,
		Map<UUID, PersonRefResponse> people) {
		return payments.stream()
			.sorted(Comparator.comparing(DuesPayment::getConfirmedAt).thenComparing(DuesPayment::getCreatedAt)
				.reversed())
			.map(payment -> new DuesPaymentResponse(payment.getId(), payment.getAmount(), payment.getPaidOn(),
				people.get(payment.getConfirmedBy()), payment.getConfirmedAt(), payment.getTransactionId()))
			.toList();
	}

	private Map<UUID, PersonRefResponse> peopleOf(List<DuesItem> items, Map<UUID, List<DuesPayment>> payments) {
		return views.people(Stream.concat(items.stream().map(DuesItem::getExemptionBy),
			payments.values().stream().flatMap(List::stream).map(DuesPayment::getConfirmedBy)).toList());
	}

	private Map<UUID, List<DuesPayment>> paymentsOf(List<DuesItem> items) {
		if (items.isEmpty()) {
			return Map.of();
		}
		return paymentRepository.findByItemIdIn(items.stream().map(DuesItem::getId).toList()).stream()
			.collect(Collectors.groupingBy(DuesPayment::getItemId));
	}

	private Map<UUID, DuesCampaignTotals> totalsOf(List<DuesCampaign> campaigns) {
		List<UUID> ids = campaigns.stream().map(DuesCampaign::getId).toList();
		Map<UUID, DuesCampaignTotals> found = itemRepository.totalsOf(ids).stream()
			.collect(Collectors.toMap(DuesCampaignTotals::campaignId, Function.identity()));
		return ids.stream().collect(Collectors.toMap(Function.identity(),
			id -> found.getOrDefault(id, DuesCampaignTotals.empty(id))));
	}

	private static DuesCampaignSummaryResponse summary(DuesCampaign campaign, DuesCampaignTotals totals) {
		return new DuesCampaignSummaryResponse(campaign.getId(), campaign.getName(), campaign.getAmount(),
			campaign.getDueOn(), campaign.getStatus(), totals.memberCount(), totals.settledCount(),
			totals.expectedAmount(), totals.collectedAmount(), campaign.getOpenedAt(), campaign.getClosedAt());
	}

}
