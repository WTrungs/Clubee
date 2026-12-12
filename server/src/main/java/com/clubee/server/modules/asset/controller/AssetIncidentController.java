package com.clubee.server.modules.asset.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.asset.dto.AssetIncidentResponse;
import com.clubee.server.modules.asset.dto.CreateIncidentRequest;
import com.clubee.server.modules.asset.service.AssetIncidentService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class AssetIncidentController {

	private final AssetIncidentService incidentService;

	@PostMapping("/assets/{assetId}/incidents")
	@ResponseStatus(HttpStatus.CREATED)
	AssetIncidentResponse create(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID assetId,
			@RequestBody CreateIncidentRequest request) {
		return incidentService.create(clubId, assetId, user.id(), request);
	}

	@GetMapping("/asset-incidents")
	PageResponse<AssetIncidentResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) UUID assetId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return incidentService.list(clubId, user.id(), assetId, page, size);
	}

}
