package com.clubee.server.modules.notification.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.notification.dto.AnnouncementAudienceResponse;
import com.clubee.server.modules.notification.dto.AnnouncementReceiptResponse;
import com.clubee.server.modules.notification.dto.PinAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementResponse;
import com.clubee.server.modules.notification.dto.SentAnnouncementResponse;
import com.clubee.server.modules.notification.service.AnnouncementService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class AnnouncementController {

	private final AnnouncementService announcementService;

	@GetMapping("/announcement-audiences")
	List<AnnouncementAudienceResponse> audiences(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId) {
		return announcementService.audiences(clubId, user.id());
	}

	@PostMapping("/announcements")
	@ResponseStatus(HttpStatus.CREATED)
	SendAnnouncementResponse send(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody SendAnnouncementRequest request) {
		return announcementService.send(clubId, user.id(), request);
	}

	@GetMapping("/announcements/{announcementId}/receipts")
	PageResponse<AnnouncementReceiptResponse> receipts(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId, @PathVariable String announcementId, @RequestParam(required = false) String read,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
		return announcementService.receipts(clubId, announcementId, user.id(), read, page, size);
	}

	@PutMapping("/announcements/{announcementId}/pin")
	SentAnnouncementResponse pin(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String announcementId, @RequestBody PinAnnouncementRequest request) {
		return announcementService.pin(clubId, announcementId, user.id(), request);
	}

}
