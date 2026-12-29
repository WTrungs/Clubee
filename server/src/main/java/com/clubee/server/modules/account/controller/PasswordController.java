package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.SessionRevoker;
import com.clubee.server.modules.account.dto.ChangePasswordRequest;
import com.clubee.server.modules.account.dto.CompletePasswordResetRequest;
import com.clubee.server.modules.account.dto.PasswordResetLinkResponse;
import com.clubee.server.modules.account.dto.PasswordResetRequest;
import com.clubee.server.modules.account.service.PasswordService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PasswordController {

	private final PasswordService passwordService;

	private final SessionRevoker sessionRevoker;

	@PostMapping("/auth/password-reset-requests")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void requestReset(@RequestBody PasswordResetRequest request) {
		passwordService.requestReset(request.email());
	}

	@GetMapping("/auth/password-resets/{token}")
	PasswordResetLinkResponse resetLink(@PathVariable String token) {
		return passwordService.describeReset(token);
	}

	@PostMapping("/auth/password-resets/{token}/completion")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void completeReset(@PathVariable String token, @RequestBody CompletePasswordResetRequest request,
			@AuthenticationPrincipal CurrentUser user, HttpServletRequest httpRequest) {
		UUID accountId = passwordService.completeReset(token, request.newPassword());
		HttpSession session = httpRequest.getSession(false);
		if (user != null && user.id().equals(accountId) && session != null) {
			session.invalidate();
			SecurityContextHolder.clearContext();
		}
		sessionRevoker.revokeAll(accountId);
	}

	@PostMapping("/me/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void changePassword(@Valid @RequestBody ChangePasswordRequest request,
			@AuthenticationPrincipal CurrentUser user, HttpServletRequest httpRequest) {
		passwordService.change(user.id(), request);
		sessionRevoker.revokeAllExcept(user.id(), httpRequest.getSession().getId());
	}

}
