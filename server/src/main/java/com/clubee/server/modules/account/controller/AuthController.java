package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.account.dto.CurrentUserResponse;
import com.clubee.server.modules.account.dto.LoginRequest;
import com.clubee.server.modules.account.dto.RegisterRequest;
import com.clubee.server.modules.account.dto.RegisterResponse;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.service.AccountService;
import com.clubee.server.modules.account.service.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AccountService accountService;

	private final SessionAuthenticator sessionAuthenticator;

	private final CurrentUserService currentUserService;

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
		return new RegisterResponse(accountService.register(request).getEmail());
	}

	@PostMapping("/login")
	CurrentUserResponse login(
			@RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		Account account = accountService.authenticate(request.email(), request.password());
		CurrentUserResponse response = currentUserService.describe(account);
		sessionAuthenticator.signIn(
			new CurrentUser(account.getId(), account.getAccountType().name()), httpRequest, httpResponse);
		return response;
	}

}
