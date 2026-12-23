package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.dto.FundDetailResponse;
import com.clubee.server.modules.finance.dto.FundSummaryResponse;
import com.clubee.server.modules.finance.dto.FundTransitionRequest;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.FundStatus;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FundService {

	static final int DEFAULT_PAGE_SIZE = 20;

	private final FinanceGate gate;

	private final GeneralFunds generalFunds;

	private final FundRepository fundRepository;

	private final FinanceViews views;

	private final FundEvents fundEvents;

	private final FundSettlement settlement;

	@Transactional(readOnly = true)
	public PageResponse<FundSummaryResponse> list(UUID clubId, UUID accountId, String kind, String status, int page,
		int size) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		generalFunds.ensure(clubId);
		FundKind kindFilter = Inputs.enumOf(FundKind.class, kind).orElse(null);
		FundStatus statusFilter = Inputs.enumOf(FundStatus.class, status).orElse(null);
		boolean badFilter = (kind != null && kindFilter == null) || (status != null && statusFilter == null);
		List<Fund> visible = badFilter ? List.of() : fundRepository.findByClubId(clubId).stream()
			.filter(viewer::canViewFund)
			.filter(fund -> kindFilter == null || fund.getKind() == kindFilter)
			.filter(fund -> statusFilter == null || fund.getStatus() == statusFilter)
			.toList();
		Map<UUID, FundEvent> events = fundEvents.eventsOf(visible);
		List<Fund> ordered = visible.stream()
			.sorted(Comparator.comparing((Fund fund) -> fund.isGeneral() ? 0 : 1)
				.thenComparing(fund -> startOf(fund, events), Comparator.reverseOrder())
				.thenComparing(Fund::getId))
			.toList();
		return Pages.slice(ordered, page, size, DEFAULT_PAGE_SIZE,
			fund -> views.fundSummary(viewer, fund, eventOf(fund, events)));
	}

	@Transactional(readOnly = true)
	public FundDetailResponse get(UUID clubId, UUID fundId, UUID accountId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		generalFunds.ensure(clubId);
		return views.fundDetail(viewer, requireVisible(viewer, fundRepository.findByIdAndClubId(fundId, clubId)));
	}

	@Transactional
	public FundDetailResponse transition(UUID clubId, UUID fundId, UUID accountId, FundTransitionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Fund fund = requireVisible(viewer, fundRepository.lockByIdAndClubId(fundId, clubId));
		if (!"SETTLE".equals(request.action())) {
			new FieldErrors().add("action", "validation.finance.action.invalid").throwIfAny();
		}
		if (!viewer.has(Permission.FIN_12)) {
			FinanceGate.forbid("error.finance.forbidden.settle");
		}
		FinanceGate.requireVersion(request.version(), fund.getVersion(), "error.finance.version.fund");
		return views.fundDetail(viewer, settlement.settle(viewer, fund, request.shares()));
	}

	private static FundEvent eventOf(Fund fund, Map<UUID, FundEvent> events) {
		return fund.isGeneral() ? null : events.get(fund.getEventId());
	}

	private static Instant startOf(Fund fund, Map<UUID, FundEvent> events) {
		FundEvent event = eventOf(fund, events);
		return event == null ? Instant.EPOCH : event.startAt();
	}

	private static Fund requireVisible(FinanceViewer viewer, Optional<Fund> found) {
		Fund fund = found.orElseThrow(() -> new BusinessException(ErrorCode.FUND_NOT_FOUND));
		if (!viewer.canViewFund(fund)) {
			FinanceGate.forbidFund(fund);
		}
		return fund;
	}

}
