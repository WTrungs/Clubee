package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.MyDuesItemResponse;
import com.clubee.server.modules.finance.service.DuesService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyDuesController {

	private final DuesService duesService;

	@GetMapping("/me/dues")
	List<MyDuesItemResponse> listMine(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String clubId) {
		return duesService.listMine(user.id(), clubId);
	}

}
