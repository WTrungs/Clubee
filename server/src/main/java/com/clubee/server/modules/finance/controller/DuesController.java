package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.CloseDuesCampaignRequest;
import com.clubee.server.modules.finance.dto.DuesCampaignDetailResponse;
import com.clubee.server.modules.finance.dto.DuesCampaignSummaryResponse;
import com.clubee.server.modules.finance.dto.DuesCandidateResponse;
import com.clubee.server.modules.finance.dto.DuesItemResponse;
import com.clubee.server.modules.finance.dto.OpenDuesRequest;
import com.clubee.server.modules.finance.dto.RecordDuesPaymentRequest;
import com.clubee.server.modules.finance.dto.SetDuesExemptionRequest;
import com.clubee.server.modules.finance.dto.UpdateDuesCampaignRequest;
import com.clubee.server.modules.finance.service.DuesCommands;
import com.clubee.server.modules.finance.service.DuesService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class DuesController {

	private final DuesService duesService;

	private final DuesCommands duesCommands;

	@GetMapping("/dues-campaigns")
	PageResponse<DuesCampaignSummaryResponse> listCampaigns(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId, @RequestParam(required = false) String status,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return duesService.listCampaigns(clubId, user.id(), status, page, size);
	}

	@PostMapping("/dues-campaigns")
	@ResponseStatus(HttpStatus.CREATED)
	DuesCampaignDetailResponse open(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody OpenDuesRequest request) {
		return duesCommands.open(clubId, user.id(), request);
	}

	@GetMapping("/dues-candidates")
	List<DuesCandidateResponse> listCandidates(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId, @RequestParam(required = false) String q) {
		return duesService.listCandidates(clubId, user.id(), q);
	}

	@GetMapping("/dues-campaigns/{campaignId}")
	DuesCampaignDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID campaignId) {
		return duesService.get(clubId, campaignId, user.id());
	}

	@PatchMapping("/dues-campaigns/{campaignId}")
	DuesCampaignDetailResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID campaignId, @RequestBody UpdateDuesCampaignRequest request) {
		return duesCommands.update(clubId, campaignId, user.id(), request);
	}

	@GetMapping("/dues-campaigns/{campaignId}/items")
	PageResponse<DuesItemResponse> listItems(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID campaignId, @RequestParam(required = false) String status,
		@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "50") int size) {
		return duesService.listItems(clubId, campaignId, user.id(), status, q, page, size);
	}

	@PutMapping("/dues-campaigns/{campaignId}/items/{itemId}/exemption")
	DuesItemResponse setExemption(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID campaignId, @PathVariable UUID itemId, @RequestBody SetDuesExemptionRequest request) {
		return duesCommands.setExemption(clubId, campaignId, itemId, user.id(), request);
	}

	@PostMapping("/dues-campaigns/{campaignId}/items/{itemId}/payments")
	@ResponseStatus(HttpStatus.CREATED)
	DuesItemResponse recordPayment(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID campaignId, @PathVariable UUID itemId, @RequestBody RecordDuesPaymentRequest request) {
		return duesCommands.recordPayment(clubId, campaignId, itemId, user.id(), request);
	}

	@PostMapping("/dues-campaigns/{campaignId}/closure")
	DuesCampaignDetailResponse close(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID campaignId, @RequestBody CloseDuesCampaignRequest request) {
		return duesCommands.close(clubId, campaignId, user.id(), request);
	}

}
