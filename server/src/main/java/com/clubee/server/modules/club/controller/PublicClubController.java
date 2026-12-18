package com.clubee.server.modules.club.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.club.dto.PublicClubCardResponse;
import com.clubee.server.modules.club.dto.PublicClubProfileResponse;
import com.clubee.server.modules.club.service.ClubDirectoryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/public")
@RequiredArgsConstructor
public class PublicClubController {

	private final ClubDirectoryService directoryService;

	@GetMapping("/clubs")
	PageResponse<PublicClubCardResponse> clubs(@RequestParam(required = false) String q,
		@RequestParam(required = false) String field, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "12") int size) {
		return directoryService.publicClubs(q, field, page, size);
	}

	@GetMapping("/club-fields")
	List<String> fields() {
		return directoryService.publicFields();
	}

	@GetMapping("/clubs/{clubId}")
	PublicClubProfileResponse club(@PathVariable UUID clubId) {
		return directoryService.publicProfile(clubId);
	}

}
