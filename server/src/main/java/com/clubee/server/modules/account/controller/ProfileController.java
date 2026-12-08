package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.dto.EmailChangeReceipt;
import com.clubee.server.modules.account.dto.EmailChangeRequest;
import com.clubee.server.modules.account.dto.ProfileResponse;
import com.clubee.server.modules.account.dto.UpdateProfileRequest;
import com.clubee.server.modules.account.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
public class ProfileController {

	private final ProfileService profileService;

	@GetMapping("/profile")
	ProfileResponse profile(@AuthenticationPrincipal CurrentUser user) {
		return profileService.get(user.id());
	}

	@PatchMapping("/profile")
	ProfileResponse update(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody UpdateProfileRequest request) {
		return profileService.update(user.id(), request);
	}

	@PostMapping("/email-change-requests")
	@ResponseStatus(HttpStatus.ACCEPTED)
	EmailChangeReceipt requestEmailChange(
			@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody EmailChangeRequest request) {
		return profileService.requestEmailChange(user.id(), request);
	}

}
