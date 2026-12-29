package com.clubee.server.modules.notification.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.notification.dto.NotificationDetailResponse;
import com.clubee.server.modules.notification.dto.NotificationSummaryResponse;
import com.clubee.server.modules.notification.dto.SentAnnouncementResponse;
import com.clubee.server.modules.notification.dto.UnreadCountResponse;
import com.clubee.server.modules.notification.service.AnnouncementService;
import com.clubee.server.modules.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
public class NotificationController {

	private final NotificationService notificationService;

	private final AnnouncementService announcementService;

	@GetMapping("/notifications")
	PageResponse<NotificationSummaryResponse> list(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String category, @RequestParam(required = false) String unread,
		@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		return notificationService.list(user.id(), category, unread, q, page, size);
	}

	@GetMapping("/notifications/unread-count")
	UnreadCountResponse unreadCount(@AuthenticationPrincipal CurrentUser user) {
		return notificationService.unreadCount(user.id());
	}

	@GetMapping("/notifications/{notificationId}")
	NotificationDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable String notificationId) {
		return notificationService.get(user.id(), notificationId);
	}

	@PostMapping("/notifications/{notificationId}/read")
	NotificationSummaryResponse markRead(@AuthenticationPrincipal CurrentUser user,
		@PathVariable String notificationId) {
		return notificationService.markRead(user.id(), notificationId);
	}

	@PostMapping("/notifications/read-all")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void markAllRead(@AuthenticationPrincipal CurrentUser user) {
		notificationService.markAllRead(user.id());
	}

	@GetMapping("/sent-announcements")
	PageResponse<SentAnnouncementResponse> sent(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return announcementService.sent(user.id(), page, size);
	}

}
