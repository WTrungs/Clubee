package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.finance.dto.DuesCampaignDetailResponse;
import com.clubee.server.modules.finance.dto.DuesCampaignSummaryResponse;
import com.clubee.server.modules.finance.dto.DuesCandidateResponse;
import com.clubee.server.modules.finance.dto.DuesItemResponse;
import com.clubee.server.modules.finance.dto.MyDuesItemResponse;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesCampaignStatus;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.DuesItemStatus;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DuesService {

	static final Set<MemberStatus> DUES_STATUSES = Collections.unmodifiableSet(
		EnumSet.of(MemberStatus.PROBATION, MemberStatus.ACTIVE));

	static final int CAMPAIGN_PAGE_SIZE = 20;

	static final int ITEM_PAGE_SIZE = 50;

	private final FinanceGate gate;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final DuesViews duesViews;

	private final MembershipQuery membershipQuery;

	private final MemberDepartments departments;

	private final AccountDirectory accountDirectory;

	private final ClubQuery clubQuery;

	private final Clock clock;

	static void requireView(FinanceViewer viewer) {
		if (!viewer.has(Permission.FIN_14)) {
			FinanceGate.forbid("error.finance.forbidden.viewDues");
		}
	}

	private static boolean present(String value) {
		return value != null && !value.isBlank();
	}

	static Collator nameOrder() {
		return Collator.getInstance(Locale.of("vi"));
	}

	@Transactional(readOnly = true)
	public List<MyDuesItemResponse> listMine(UUID accountId, String clubId) {
		List<DuesItem> items;
		if (clubId == null || clubId.isBlank()) {
			items = itemRepository.findByAccountId(accountId);
		}
		else {
			Optional<UUID> club = Inputs.uuid(clubId);
			items = club.isEmpty() ? List.of() : itemRepository.findByAccountIdAndClubId(accountId, club.get());
		}
		if (items.isEmpty()) {
			return List.of();
		}
		Map<UUID, DuesCampaign> campaigns = campaignRepository
			.findByIdIn(items.stream().map(DuesItem::getCampaignId).collect(Collectors.toSet())).stream()
			.collect(Collectors.toMap(DuesCampaign::getId, Function.identity()));
		Map<UUID, String> clubNames = clubQuery.namesOf(
			campaigns.values().stream().map(DuesCampaign::getClubId).collect(Collectors.toSet()));
		List<DuesItem> ordered = items.stream()
			.filter(item -> campaigns.containsKey(item.getCampaignId()))
			.sorted(Comparator.comparing((DuesItem item) -> campaigns.get(item.getCampaignId()).getOpenedAt())
				.reversed())
			.toList();
		return duesViews.mine(ordered, campaigns, clubNames, LocalDate.now(clock));
	}

	@Transactional(readOnly = true)
	public PageResponse<DuesCampaignSummaryResponse> listCampaigns(UUID clubId, UUID accountId, String status,
		int page, int size) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		requireView(viewer);
		Optional<DuesCampaignStatus> statusFilter = Inputs.enumOf(DuesCampaignStatus.class, status);
		new FieldErrors().addIf(present(status) && statusFilter.isEmpty(), "status",
			"validation.finance.status.invalid").throwIfAny();
		List<DuesCampaign> campaigns = campaignRepository.findByClubId(clubId).stream()
			.filter(campaign -> statusFilter.isEmpty() || campaign.getStatus() == statusFilter.get())
			.sorted(Comparator.comparing((DuesCampaign campaign) -> campaign.isOpen() ? 0 : 1)
				.thenComparing(DuesCampaign::getOpenedAt, Comparator.reverseOrder()))
			.toList();
		PageResponse<DuesCampaign> slice = Pages.slice(campaigns, page, size, CAMPAIGN_PAGE_SIZE,
			Function.identity());
		return new PageResponse<>(duesViews.summaries(slice.content()), slice.page(), slice.size(),
			slice.totalElements(), slice.totalPages());
	}

	@Transactional(readOnly = true)
	public List<DuesCandidateResponse> listCandidates(UUID clubId, UUID accountId, String q) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		requireView(viewer);
		String keyword = SearchText.normalize(q);
		List<UUID> accountIds = membershipQuery.findByStatuses(clubId, DUES_STATUSES).stream()
			.map(MembershipView::accountId)
			.toList();
		Map<UUID, PersonName> names = accountIds.isEmpty() ? Map.of() : accountDirectory.namesOf(accountIds);
		Map<UUID, String> departmentNames = departments.namesOf(clubId, accountIds);
		Collator collator = nameOrder();
		return names.values().stream()
			.filter(name -> keyword.isEmpty() || SearchText.normalize(name.fullName()).contains(keyword))
			.sorted(Comparator.comparing(PersonName::fullName, collator))
			.map(name -> new DuesCandidateResponse(name.id(), name.fullName(), departmentNames.get(name.id())))
			.toList();
	}

	@Transactional(readOnly = true)
	public DuesCampaignDetailResponse get(UUID clubId, UUID campaignId, UUID accountId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		requireView(viewer);
		DuesCampaign campaign = campaignRepository.findByIdAndClubId(campaignId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CAMPAIGN_NOT_FOUND));
		return duesViews.detail(viewer, campaign);
	}

	@Transactional(readOnly = true)
	public PageResponse<DuesItemResponse> listItems(UUID clubId, UUID campaignId, UUID accountId, String status,
		String q, int page, int size) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		requireView(viewer);
		DuesCampaign campaign = campaignRepository.findByIdAndClubId(campaignId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CAMPAIGN_NOT_FOUND));
		Optional<DuesItemStatus> statusFilter = Inputs.enumOf(DuesItemStatus.class, status);
		new FieldErrors().addIf(present(status) && statusFilter.isEmpty(), "status",
			"validation.finance.status.invalid").throwIfAny();
		String keyword = SearchText.normalize(q);
		Collator collator = nameOrder();
		List<DuesItem> items = itemRepository.findByCampaignId(campaign.getId()).stream()
			.filter(item -> statusFilter.isEmpty() || item.status() == statusFilter.get())
			.filter(item -> keyword.isEmpty() || SearchText.normalize(item.getMemberName() + " "
				+ (item.getDepartmentName() == null ? "" : item.getDepartmentName())).contains(keyword))
			.sorted(Comparator.comparing(DuesItem::getMemberName, collator))
			.toList();
		PageResponse<DuesItem> slice = Pages.slice(items, page, size, ITEM_PAGE_SIZE, Function.identity());
		return new PageResponse<>(duesViews.items(slice.content()), slice.page(), slice.size(),
			slice.totalElements(), slice.totalPages());
	}

}
