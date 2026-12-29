package com.clubee.server.modules.event.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.event.dto.GuestPassResponse;
import com.clubee.server.modules.event.dto.GuestRegistrationRequest;
import com.clubee.server.modules.event.dto.PublicEventDetailResponse;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.event.service.GuestPassService;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/public")
@RequiredArgsConstructor
public class PublicEventController {

	private final GuestPassService guestPassService;

	private final EventService eventService;

	@GetMapping("/events/{eventId}")
	PublicEventDetailResponse getPublicEvent(@PathVariable UUID eventId) {
		return guestPassService.getPublicEvent(eventId);
	}

	@GetMapping("/events/{eventId}/cover")
	ResponseEntity<byte[]> cover(@PathVariable UUID eventId, @AuthenticationPrincipal CurrentUser user) {
		UUID viewerId = user == null ? null : user.id();
		StoredFileContent content = eventService.downloadCover(eventId, viewerId);
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_TYPE, content.contentType())
			.cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
			.body(content.content());
	}

	@PostMapping("/events/{eventId}/guest-registrations")
	@ResponseStatus(HttpStatus.CREATED)
	GuestPassResponse registerGuest(@PathVariable UUID eventId, @RequestBody GuestRegistrationRequest request) {
		return guestPassService.registerGuest(eventId, request);
	}

	@GetMapping("/guest-passes/{code}")
	GuestPassResponse getPass(@PathVariable String code) {
		return guestPassService.getPass(code);
	}

	@PostMapping("/guest-passes/{code}/cancellation")
	GuestPassResponse cancelPass(@PathVariable String code) {
		return guestPassService.cancelPass(code);
	}

}
