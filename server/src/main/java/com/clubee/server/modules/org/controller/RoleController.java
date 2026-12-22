package com.clubee.server.modules.org.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.RoleResponse;
import com.clubee.server.modules.org.dto.RoleListResponse;
import com.clubee.server.modules.org.service.RoleQueryService;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.org.service.RoleLifecycleService;
import com.clubee.server.modules.org.dto.UpdateRoleRequest;
import com.clubee.server.modules.org.dto.VersionRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/roles")
@RequiredArgsConstructor
public class RoleController {

	private final RoleManagementService service;
	private final RoleQueryService queries;
	private final RoleLifecycleService lifecycle;

	@GetMapping
	RoleListResponse list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return queries.list(clubId, user.id());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	RoleResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@Valid @RequestBody CreateRoleRequest request) {
		return service.create(clubId, user.id(), request);
	}

	@PatchMapping("/{roleId}")
	RoleResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID roleId, @Valid @RequestBody UpdateRoleRequest request) {
		return lifecycle.update(clubId, user.id(), roleId, request);
	}

	@PostMapping("/{roleId}/archiving")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void archive(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID roleId, @Valid @RequestBody VersionRequest request) {
		lifecycle.archive(clubId, user.id(), roleId, request.version());
	}

	@PostMapping("/template-restoration")
	RoleListResponse restore(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return lifecycle.restore(clubId, user.id());
	}
}
