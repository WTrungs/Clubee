package com.clubee.server.modules.org.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.RoleResponse;
import com.clubee.server.modules.org.service.RoleManagementService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/roles")
@RequiredArgsConstructor
public class RoleController {

	private final RoleManagementService service;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	RoleResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@Valid @RequestBody CreateRoleRequest request) {
		return service.create(clubId, user.id(), request);
	}
}
