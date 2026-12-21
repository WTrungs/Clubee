package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.dto.NotificationPreferencesResponse;
import com.clubee.server.modules.account.dto.UpdateNotificationPreferencesRequest;
import com.clubee.server.modules.account.service.NotificationPreferencesService;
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
public class NotificationPreferencesController {

	private final NotificationPreferencesService service;

	@GetMapping
	NotificationPreferencesResponse get(@AuthenticationPrincipal CurrentUser user) {
		return service.get(user.id());
	}

	@PutMapping
	NotificationPreferencesResponse update(@AuthenticationPrincipal CurrentUser user,
			@RequestBody UpdateNotificationPreferencesRequest request) {
		return service.update(user.id(), request);
	}
}
