package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.FundDetailResponse;
import com.clubee.server.modules.finance.dto.FundSummaryResponse;
import com.clubee.server.modules.finance.dto.FundTransitionRequest;
import com.clubee.server.modules.finance.service.FundService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/funds")
@RequiredArgsConstructor
public class FundController {

	private final FundService fundService;

	@GetMapping
	PageResponse<FundSummaryResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String kind, @RequestParam(required = false) String status,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return fundService.list(clubId, user.id(), kind, status, page, size);
	}

	@GetMapping("/{fundId}")
	FundDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID fundId) {
		return fundService.get(clubId, fundId, user.id());
	}

	@PostMapping("/{fundId}/transitions")
	FundDetailResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID fundId, @RequestBody FundTransitionRequest request) {
		return fundService.transition(clubId, fundId, user.id(), request);
	}

}
