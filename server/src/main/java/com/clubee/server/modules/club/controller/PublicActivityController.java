package com.clubee.server.modules.club.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.club.dto.OpenActivityResponse;
import com.clubee.server.modules.club.dto.PublicActivityResponse;
import com.clubee.server.modules.club.service.OpenActivityService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PublicActivityController {

	private final OpenActivityService activityService;

	@GetMapping("/public/activities")
	PageResponse<OpenActivityResponse> open(@RequestParam(required = false) String type,
		@RequestParam(required = false) String field, @RequestParam(required = false) String q,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
		return activityService.ofAllClubs(new OpenActivityService.Search(type, field, q, page, size));
	}

	@GetMapping("/me/open-activities")
	PageResponse<OpenActivityResponse> openForMe(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String type, @RequestParam(required = false) String field,
		@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "12") int size) {
		return activityService.ofClubsWithout(user.id(), new OpenActivityService.Search(type, field, q, page, size));
	}

	@GetMapping("/public/clubs/{clubId}/activities")
	PageResponse<PublicActivityResponse> past(@PathVariable UUID clubId, @RequestParam(defaultValue = "0") int page) {
		return activityService.past(clubId, page);
	}

}
