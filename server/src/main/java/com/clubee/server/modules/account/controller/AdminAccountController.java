package com.clubee.server.modules.account.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.SessionRevoker;
import com.clubee.server.modules.account.api.AdminClubView;
import com.clubee.server.modules.account.dto.AccountTransitionRequest;
import com.clubee.server.modules.account.dto.AdminAccountDetail;
import com.clubee.server.modules.account.dto.AdminAccountView;
import com.clubee.server.modules.account.dto.AdminMetrics;
import com.clubee.server.modules.account.service.AdminAccountService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminAccountController {
	private final AdminAccountService service;
	private final SessionRevoker sessionRevoker;

	@GetMapping("/metrics")
	AdminMetrics metrics(@AuthenticationPrincipal CurrentUser user) { return service.metrics(user); }

	@GetMapping("/accounts")
	PageResponse<AdminAccountView> accounts(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) String q, @RequestParam(required = false) String status,
			@RequestParam(required = false) String type, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return service.list(user, q, status, type, page, size);
	}

	@GetMapping("/accounts/{userId}")
	AdminAccountDetail account(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID userId) {
		return service.detail(user, userId);
	}

	@GetMapping("/clubs")
	PageResponse<AdminClubView> clubs(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) String q, @RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return service.clubs(user, q, status, page, size);
	}

	@PostMapping("/accounts/{userId}/transitions")
	AdminAccountView transition(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID userId,
			@RequestBody AccountTransitionRequest request) {
		AdminAccountView result = service.transition(user, userId, request);
		if ("LOCK".equals(request.action())) sessionRevoker.revokeAll(userId);
		return result;
	}

	@PostMapping("/accounts/{userId}/password-reset-links")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void passwordReset(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID userId) {
		service.resetPassword(user, userId);
	}
}
