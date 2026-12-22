package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.finance.dto.AdvanceDetailResponse;
import com.clubee.server.modules.finance.dto.AdvanceSummaryResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.ProposeAdvanceRequest;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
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
public class AdvanceService {

	static final int DEFAULT_PAGE_SIZE = 20;

	static final int SETTLE_MAX_DAYS = 90;

	static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final FinanceGate gate;

	private final GeneralFunds generalFunds;

	private final FundRepository fundRepository;

	private final AdvanceRepository advanceRepository;

	private final AdvanceViews advanceViews;

	private final FinanceViews views;

	private final FinanceNotices notices;

	private final FundEvents fundEvents;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<AdvanceSummaryResponse> list(UUID clubId, UUID accountId, AdvanceFilter filter, int page,
		int size) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		generalFunds.ensure(clubId);
		UUID fundId = null;
		if (filter.fundId() != null && !filter.fundId().isBlank()) {
			Fund fund = Inputs.uuid(filter.fundId())
				.flatMap(id -> fundRepository.findByIdAndClubId(id, clubId))
				.orElseThrow(() -> new BusinessException(ErrorCode.FUND_NOT_FOUND));
			boolean hasOwn = advanceRepository.existsByFundIdAndRequesterId(fund.getId(), accountId);
			if (!viewer.canListAdvances(fund, hasOwn)) {
				FinanceGate.forbid("error.finance.forbidden.listAdvances");
			}
			fundId = fund.getId();
		}
		List<AdvanceStatus> statuses = filter.statuses() == null ? List.of() : filter.statuses().stream()
			.map(value -> Inputs.enumOf(AdvanceStatus.class, value).orElse(null))
			.toList();
		LocalDate today = LocalDate.now(clock);
		String keyword = SearchText.normalize(filter.q());
		UUID onlyFund = fundId;
		Map<UUID, Fund> funds = fundRepository.findByClubId(clubId).stream()
			.collect(Collectors.toMap(Fund::getId, Function.identity()));
		List<Advance> candidates = advanceRepository.findByClubId(clubId).stream()
			.filter(advance -> viewer.canViewAdvance(advance, funds.get(advance.getFundId())))
			.filter(advance -> onlyFund == null || advance.getFundId().equals(onlyFund))
			.filter(advance -> statuses.isEmpty() || statuses.contains(advance.getStatus()))
			.filter(advance -> !filter.mine() || advance.getRequesterId().equals(accountId))
			.filter(advance -> !filter.overdue() || advance.overdueOn(today))
			.toList();
		if (!keyword.isEmpty()) {
			Map<UUID, PersonRefResponse> people = views.people(
				candidates.stream().map(Advance::getRequesterId).toList());
			candidates = candidates.stream()
				.filter(advance -> SearchText.normalize(advance.getPurpose() + " "
					+ people.get(advance.getRequesterId()).fullName()).contains(keyword))
				.toList();
		}
		List<Advance> ordered = candidates.stream()
			.sorted(Comparator.comparing(Advance::getCreatedAt).thenComparing(Advance::getId).reversed())
			.toList();
		PageResponse<Advance> slice = Pages.slice(ordered, page, size, DEFAULT_PAGE_SIZE, Function.identity());
		return new PageResponse<>(advanceViews.summaries(viewer, slice.content()), slice.page(), slice.size(),
			slice.totalElements(), slice.totalPages());
	}

	@Transactional(readOnly = true)
	public AdvanceDetailResponse get(UUID clubId, UUID advanceId, UUID accountId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		return advanceViews.detail(viewer, visibleAdvance(viewer, advanceId));
	}

	@Transactional
	public AdvanceDetailResponse propose(UUID clubId, UUID accountId, ProposeAdvanceRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Fund general = generalFunds.ensure(clubId);
		Fund fund = Inputs.uuid(request.fundId())
			.flatMap(id -> id.equals(general.getId()) ? Optional.of(general)
				: fundRepository.lockByIdAndClubId(id, clubId))
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION)
				.withFieldError("fundId", "validation.finance.fundId.invalid"));
		if (!viewer.canPropose(fund, Permission.FIN_07)) {
			FinanceGate.forbid("error.finance.forbidden.proposeAdvance");
		}
		if (!fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
		if (fundEvents.refundOnly(fund)) {
			throw new BusinessException(ErrorCode.EVENT_CANCELLED).withDetail("error.finance.advance.eventCancelled");
		}
		LocalDate today = LocalDate.now(clock);
		Optional<Advance> overdue = advanceRepository
			.findByClubIdAndRequesterIdAndStatusIn(clubId, accountId, AdvanceStatus.HELD).stream()
			.filter(advance -> advance.overdueOn(today))
			.min(Comparator.comparing(Advance::getSettleBy));
		if (overdue.isPresent()) {
			Advance late = overdue.get();
			throw new BusinessException(ErrorCode.ADVANCE_OVERDUE, late.getPurpose(), Money.format(late.getAmount()),
				DATE.format(late.getSettleBy()));
		}
		String purpose = Inputs.trim(request.purpose());
		Optional<FinanceCategory> category = Inputs.enumOf(FinanceCategory.class, request.category())
			.filter(FinanceCategory.ADVANCE::contains);
		Optional<LocalDate> settleBy = Inputs.date(request.settleBy())
			.filter(date -> !date.isBefore(today) && !date.isAfter(today.plusDays(SETTLE_MAX_DAYS)));
		new FieldErrors()
			.addIf(!Inputs.validAmount(request.amount()), "amount", "validation.finance.amount.range")
			.addIf(!Inputs.lengthBetween(purpose, Inputs.REASON_MIN, Inputs.REASON_MAX), "purpose",
				"validation.finance.purpose.size")
			.addIf(category.isEmpty(), "category", "validation.finance.category.advance")
			.addIf(settleBy.isEmpty(), "settleBy", "validation.finance.settleBy.range")
			.throwIfAny();
		Advance advance = advanceRepository.saveAndFlush(Advance.propose(fund, accountId, request.amount(), purpose,
			category.orElseThrow(), settleBy.orElseThrow()));
		notices.advanceProposed(advance, fund, accountId);
		return advanceViews.detail(viewer, advance);
	}

	Advance visibleAdvance(FinanceViewer viewer, UUID advanceId) {
		Advance advance = advanceRepository.findByIdAndClubId(advanceId, viewer.clubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.ADVANCE_NOT_FOUND));
		Fund fund = fundRepository.findByIdAndClubId(advance.getFundId(), viewer.clubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.ADVANCE_NOT_FOUND));
		if (!viewer.canViewAdvance(advance, fund)) {
			FinanceGate.forbid("error.finance.forbidden.viewAdvance");
		}
		return advance;
	}

}
