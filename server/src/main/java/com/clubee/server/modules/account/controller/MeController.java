package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.dto.CurrentUserResponse;
import com.clubee.server.modules.account.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MeController {

	private final AccountService accountService;

	@GetMapping("/me")
	CurrentUserResponse me(@AuthenticationPrincipal CurrentUser user) {
		return CurrentUserResponse.from(accountService.getCurrent(user.id()));
	}

}
