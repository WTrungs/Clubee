package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.AdvanceDetailResponse;
import com.clubee.server.modules.finance.dto.AdvanceSummaryResponse;
import com.clubee.server.modules.finance.dto.AdvanceTransitionRequest;
import com.clubee.server.modules.finance.dto.CloseAdvanceRequest;
import com.clubee.server.modules.finance.dto.ProposeAdvanceRequest;
import com.clubee.server.modules.finance.dto.SettlementLineDecisionRequest;
import com.clubee.server.modules.finance.dto.SubmitSettlementLineRequest;
import com.clubee.server.modules.finance.service.AdvanceFilter;
import com.clubee.server.modules.finance.service.AdvanceService;
import com.clubee.server.modules.finance.service.AdvanceTransitions;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/advances")
@RequiredArgsConstructor
public class AdvanceController {

	private final AdvanceService advanceService;

	private final AdvanceTransitions advanceTransitions;

	@GetMapping
	PageResponse<AdvanceSummaryResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String fundId,
		@RequestParam(name = "status", required = false) List<String> statuses,
		@RequestParam(defaultValue = "false") boolean mine, @RequestParam(defaultValue = "false") boolean overdue,
		@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		return advanceService.list(clubId, user.id(), new AdvanceFilter(fundId, statuses, mine, overdue, q), page,
			size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	AdvanceDetailResponse propose(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody ProposeAdvanceRequest request) {
		return advanceService.propose(clubId, user.id(), request);
	}

	@GetMapping("/{advanceId}")
	AdvanceDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID advanceId) {
		return advanceService.get(clubId, advanceId, user.id());
	}

	@PostMapping("/{advanceId}/transitions")
	AdvanceDetailResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID advanceId, @RequestBody AdvanceTransitionRequest request) {
		return advanceTransitions.transition(clubId, advanceId, user.id(), request);
	}

	@PostMapping("/{advanceId}/settlement-lines")
	@ResponseStatus(HttpStatus.CREATED)
	AdvanceDetailResponse submitLine(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID advanceId, @RequestBody SubmitSettlementLineRequest request) {
		return advanceTransitions.submitLine(clubId, advanceId, user.id(), request);
	}

	@PostMapping("/{advanceId}/settlement-lines/{lineId}/decision")
	AdvanceDetailResponse decideLine(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID advanceId, @PathVariable UUID lineId, @RequestBody SettlementLineDecisionRequest request) {
		return advanceTransitions.decideLine(clubId, advanceId, lineId, user.id(), request);
	}

	@PostMapping("/{advanceId}/closure")
	AdvanceDetailResponse close(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID advanceId, @RequestBody CloseAdvanceRequest request) {
		return advanceTransitions.close(clubId, advanceId, user.id(), request);
	}

}
