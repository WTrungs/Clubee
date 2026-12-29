package com.clubee.server.modules.org.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.org.dto.PermissionGroupRequest;
import com.clubee.server.modules.org.dto.PermissionGroupResponse;
import com.clubee.server.modules.org.dto.VersionRequest;
import com.clubee.server.modules.org.service.PermissionGroupService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/permission-groups")
@RequiredArgsConstructor
public class PermissionGroupController {
	private final PermissionGroupService service;

	@GetMapping
	List<PermissionGroupResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return service.list(clubId, user.id());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	PermissionGroupResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@Valid @RequestBody PermissionGroupRequest request) {
		return service.create(clubId, user.id(), request);
	}

	@PatchMapping("/{groupId}")
	PermissionGroupResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID groupId, @Valid @RequestBody PermissionGroupRequest request) {
		return service.update(clubId, user.id(), groupId, request);
	}

	@PostMapping("/{groupId}/archiving")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void archive(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID groupId, @Valid @RequestBody VersionRequest request) {
		service.archive(clubId, user.id(), groupId, request.version());
	}
}
