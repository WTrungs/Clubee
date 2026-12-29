package com.clubee.server.modules.club.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.club.dto.ClubDetailResponse;
import com.clubee.server.modules.club.service.ClubImageService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class ClubImageController {

	private final ClubImageService imageService;

	@PostMapping(value = "/clubs/{clubId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ClubDetailResponse changeLogo(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(name = "file", required = false) MultipartFile file) {
		return imageService.changeLogo(clubId, user.id(), file);
	}

	@PostMapping(value = "/clubs/{clubId}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ClubDetailResponse changeCover(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(name = "file", required = false) MultipartFile file) {
		return imageService.changeCover(clubId, user.id(), file);
	}

	@GetMapping("/public/clubs/{clubId}/logo")
	ResponseEntity<byte[]> logo(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return ImageResponses.of(imageService.logo(clubId, ImageResponses.viewerId(user)));
	}

	@GetMapping("/public/clubs/{clubId}/cover")
	ResponseEntity<byte[]> cover(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return ImageResponses.of(imageService.cover(clubId, ImageResponses.viewerId(user)));
	}

}
