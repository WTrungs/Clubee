package com.clubee.server.modules.org.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.org.dto.EffectivePermissionsResponse;
import com.clubee.server.modules.org.dto.PermissionCatalogResponse;
import com.clubee.server.modules.org.service.OrgPermissionViewService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OrgPermissionController {
	private final OrgPermissionViewService service;

	@GetMapping("/permission-catalog")
	PermissionCatalogResponse catalog() {
		return service.catalog();
	}

	@GetMapping("/clubs/{clubId}/effective-permissions")
	EffectivePermissionsResponse effective(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@RequestParam(required = false) UUID userId) {
		return service.effective(clubId, user.id(), userId);
	}
}
