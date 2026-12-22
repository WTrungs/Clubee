package com.clubee.server.modules.notification.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.notification.dto.NotificationPreferencesResponse;
import com.clubee.server.modules.notification.dto.UpdateNotificationPreferencesRequest;
import com.clubee.server.modules.notification.service.NotificationPreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/notification-preferences")
@RequiredArgsConstructor
public class NotificationPreferenceController {

	private final NotificationPreferenceService preferenceService;

	@GetMapping
	NotificationPreferencesResponse get(@AuthenticationPrincipal CurrentUser user) {
		return preferenceService.get(user.id());
	}

	@PutMapping
	NotificationPreferencesResponse update(@AuthenticationPrincipal CurrentUser user,
		@RequestBody UpdateNotificationPreferencesRequest request) {
		return preferenceService.update(user.id(), request);
	}

}
