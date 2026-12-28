package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.DepartmentTransferRequest;
import com.clubee.server.modules.roster.dto.DepartmentTransferResponse;
import com.clubee.server.modules.roster.service.DepartmentTransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/department-transfers")
@RequiredArgsConstructor
public class DepartmentTransferController {

	private final DepartmentTransferService service;

	@PostMapping
	DepartmentTransferResponse transfer(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestBody DepartmentTransferRequest request) {
		return service.transfer(clubId, user.id(), request);
	}

}
