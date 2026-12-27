package com.clubee.server.modules.term.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.service.TermQueryService;
import com.clubee.server.modules.term.service.TermPreparationService;
import com.clubee.server.modules.term.service.TermExtensionService;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.ExtendTermRequest;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.UpdateTermRequest;
import com.clubee.server.modules.term.dto.TermDetailResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

@RestController
@RequestMapping("/clubs/{clubId}/terms")
@RequiredArgsConstructor
public class TermController {

	private final TermQueryService termQueryService;
	private final com.clubee.server.modules.term.service.TermHistoryService history;

	@GetMapping("/{termId}/overview")
	com.clubee.server.modules.term.api.TermHistoryData.Overview overview(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID termId) {
		return history.overview(clubId, termId, user.id());
	}

	@GetMapping("/{termId}/ledger")
	com.clubee.server.common.response.PageResponse<com.clubee.server.modules.term.api.TermHistoryData.Entry> ledger(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId, @PathVariable UUID termId,
		@org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") int page,
		@org.springframework.web.bind.annotation.RequestParam(defaultValue = "50") int size) {
		return history.ledger(clubId, termId, user.id(), page, size);
	}
	private final TermPreparationService preparation;
	private final TermExtensionService extensions;
	private final com.clubee.server.modules.term.service.TermHandoverMetadata handovers;

	@GetMapping
	List<TermListItemResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return handovers.list(clubId, user.id(), termQueryService.list(clubId, user.id()));
	}

	@GetMapping("/{termId}")
	TermDetailResponse detail(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID termId) {
		var term = termQueryService.status(clubId, termId, user.id());
		return handovers.detail(clubId, user.id(), term == TermStatus.PREPARING
			? preparation.detail(clubId, termId, user.id()) : extensions.detail(clubId, termId, user.id()));
	}

	@PostMapping("/{termId}/extensions")
	TermDetailResponse extend(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID termId, @Valid @RequestBody ExtendTermRequest request) {
		return extensions.extend(clubId, termId, user.id(), request);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TermDetailResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@Valid @RequestBody CreateTermRequest request) {
		return preparation.create(clubId, user.id(), request);
	}

	@PatchMapping("/{termId}")
	TermDetailResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID termId, @Valid @RequestBody UpdateTermRequest request) {
		return preparation.update(clubId, termId, user.id(), request);
	}

}
