package com.clubee.server.modules.club.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.club.dto.ClubSettingsResponse;
import com.clubee.server.modules.club.dto.UpdateClubSettingsRequest;
import com.clubee.server.modules.club.service.ClubSettingsService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/settings")
@RequiredArgsConstructor
public class ClubSettingsController {

	private final ClubSettingsService settingsService;

	@GetMapping
	ClubSettingsResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return settingsService.get(clubId, user.id());
	}

	@PatchMapping
	ClubSettingsResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody UpdateClubSettingsRequest request) {
		return settingsService.update(clubId, user.id(), request);
	}

}
