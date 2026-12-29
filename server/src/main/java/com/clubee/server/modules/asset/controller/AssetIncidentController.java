package com.clubee.server.modules.asset.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.asset.dto.AssetIncidentPhotoResponse;
import com.clubee.server.modules.asset.dto.AssetIncidentResponse;
import com.clubee.server.modules.asset.dto.CreateIncidentRequest;
import com.clubee.server.modules.asset.service.AssetIncidentService;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class AssetIncidentController {

	private final AssetIncidentService incidentService;

	@PostMapping(value = "/asset-incident-photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	AssetIncidentPhotoResponse uploadPhoto(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(value = "file", required = false) MultipartFile file) {
		return incidentService.uploadPhoto(clubId, user.id(), file);
	}

	@GetMapping("/asset-incident-photos/{photoId}")
	ResponseEntity<byte[]> downloadPhoto(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID photoId) {
		StoredFileContent content = incidentService.downloadPhoto(clubId, photoId, user.id());
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_TYPE, content.contentType())
			.cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
			.body(content.content());
	}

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
