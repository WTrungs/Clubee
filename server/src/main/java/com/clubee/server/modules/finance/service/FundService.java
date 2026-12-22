package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.finance.dto.FundDetailResponse;
import com.clubee.server.modules.finance.dto.FundSummaryResponse;
import com.clubee.server.modules.finance.dto.FundTransitionRequest;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.FundStatus;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.util.Comparator;
import java.util.List;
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
			.sorted(Comparator.comparing((Fund fund) -> fund.isGeneral() ? 0 : 1)
				.thenComparing(Fund::getCreatedAt, Comparator.reverseOrder()))
			.toList();
		return Pages.slice(visible, page, size, DEFAULT_PAGE_SIZE, fund -> views.fundSummary(viewer, fund));
	}

	@Transactional(readOnly = true)
	public FundDetailResponse get(UUID clubId, UUID fundId, UUID accountId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		generalFunds.ensure(clubId);
		Fund fund = visibleFund(viewer, fundId);
		return views.fundDetail(viewer, fund);
	}

	@Transactional
	public FundDetailResponse transition(UUID clubId, UUID fundId, UUID accountId, FundTransitionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Fund fund = visibleFund(viewer, fundId);
		if (!"SETTLE".equals(request.action())) {
			new FieldErrors().add("action", "validation.finance.action.invalid").throwIfAny();
		}
		if (!viewer.has(Permission.FIN_12)) {
			FinanceGate.forbid("error.finance.forbidden.settle");
		}
		FinanceGate.requireVersion(request.version(), fund.getVersion(), "error.finance.version.fund");
		String detail = fund.isGeneral() ? "error.finance.settle.generalFund" : "error.finance.settle.noEvent";
		throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail(detail);
	}

	Fund visibleFund(FinanceViewer viewer, UUID fundId) {
		Fund fund = fundRepository.findByIdAndClubId(fundId, viewer.clubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.FUND_NOT_FOUND));
		if (!viewer.canViewFund(fund)) {
			FinanceGate.forbid("error.finance.forbidden.viewEventFund");
		}
		return fund;
	}

}
