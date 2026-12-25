package com.clubee.server.modules.term.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.service.TermQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/terms")
@RequiredArgsConstructor
public class TermController {

	private final TermQueryService termQueryService;

	@GetMapping
	List<TermListItemResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return termQueryService.list(clubId, user.id());
	}

}
