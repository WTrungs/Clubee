package com.clubee.server.modules.term.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.service.TermQueryService;
import com.clubee.server.modules.term.service.TermPreparationService;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.UpdateTermRequest;
import com.clubee.server.modules.term.dto.PreparingTermResponse;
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
	private final TermPreparationService preparation;

	@GetMapping
	List<TermListItemResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return termQueryService.list(clubId, user.id());
	}

	@GetMapping("/{termId}")
	PreparingTermResponse detail(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID termId) {
		return preparation.detail(clubId, termId, user.id());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	PreparingTermResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@Valid @RequestBody CreateTermRequest request) {
		return preparation.create(clubId, user.id(), request);
	}

	@PatchMapping("/{termId}")
	PreparingTermResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID termId, @Valid @RequestBody UpdateTermRequest request) {
		return preparation.update(clubId, termId, user.id(), request);
	}

}
