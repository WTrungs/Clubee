package com.clubee.server.modules.notification.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.notification.dto.DeviceTokenResponse;
import com.clubee.server.modules.notification.dto.RegisterDeviceTokenRequest;
import com.clubee.server.modules.notification.service.DeviceTokenService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/device-tokens")
@RequiredArgsConstructor
public class DeviceTokenController {

	private final DeviceTokenService deviceTokenService;

	@PostMapping
	DeviceTokenResponse register(@AuthenticationPrincipal CurrentUser user,
		@RequestBody RegisterDeviceTokenRequest request, HttpSession session) {
		return deviceTokenService.register(user.id(), session.getId(), request);
	}

}
