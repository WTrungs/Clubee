package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.dto.EmailChangeReceipt;
import com.clubee.server.modules.account.dto.EmailChangeRequest;
import com.clubee.server.modules.account.dto.ProfileResponse;
import com.clubee.server.modules.account.dto.UpdateProfileRequest;
import com.clubee.server.modules.account.service.AvatarService;
import com.clubee.server.modules.account.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
public class ProfileController {

	private final ProfileService profileService;

	private final AvatarService avatarService;

	@GetMapping("/profile")
	ProfileResponse profile(@AuthenticationPrincipal CurrentUser user) {
		return profileService.get(user.id());
	}

	@PatchMapping("/profile")
	ProfileResponse update(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody UpdateProfileRequest request) {
		return profileService.update(user.id(), request);
	}

	@PostMapping(path = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ProfileResponse uploadAvatar(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(name = "file", required = false) MultipartFile file) {
		return avatarService.upload(user.id(), file);
	}

	@PostMapping("/email-change-requests")
	@ResponseStatus(HttpStatus.ACCEPTED)
	EmailChangeReceipt requestEmailChange(
			@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody EmailChangeRequest request) {
		return profileService.requestEmailChange(user.id(), request);
	}

}
