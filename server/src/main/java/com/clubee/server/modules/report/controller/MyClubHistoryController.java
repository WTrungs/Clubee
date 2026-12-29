package com.clubee.server.modules.report.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.report.dto.ClubHistoryEntryResponse;
import com.clubee.server.modules.report.service.ClubHistoryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyClubHistoryController {

	private final ClubHistoryService historyService;

	@GetMapping("/me/club-history")
	List<ClubHistoryEntryResponse> history(@AuthenticationPrincipal CurrentUser user) {
		return historyService.history(user.id());
	}

}
