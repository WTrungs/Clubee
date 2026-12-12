package com.clubee.server.modules.asset.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.asset.dto.AssetDetailResponse;
import com.clubee.server.modules.asset.dto.AssetSummaryResponse;
import com.clubee.server.modules.asset.dto.CreateAssetRequest;
import com.clubee.server.modules.asset.dto.UpdateAssetRequest;
import com.clubee.server.modules.asset.service.AssetService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/assets")
@RequiredArgsConstructor
public class AssetController {

	private final AssetService assetService;

	@GetMapping
	PageResponse<AssetSummaryResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) String category,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return assetService.list(clubId, user.id(), category, q, page, size);
	}

	@GetMapping("/{assetId}")
	AssetDetailResponse get(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID assetId) {
		return assetService.get(clubId, assetId, user.id());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	AssetDetailResponse create(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestBody CreateAssetRequest request) {
		return assetService.create(clubId, user.id(), request);
	}

	@PatchMapping("/{assetId}")
	AssetDetailResponse update(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID assetId,
			@RequestBody UpdateAssetRequest request) {
		return assetService.update(clubId, assetId, user.id(), request);
	}

}
