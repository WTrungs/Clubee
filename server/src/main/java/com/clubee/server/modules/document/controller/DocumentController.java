package com.clubee.server.modules.document.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.document.dto.DocumentDetailResponse;
import com.clubee.server.modules.document.dto.DocumentFacetsResponse;
import com.clubee.server.modules.document.dto.DocumentOwnerRef;
import com.clubee.server.modules.document.dto.DocumentSummaryResponse;
import com.clubee.server.modules.document.dto.DownloadedDocumentFile;
import com.clubee.server.modules.document.dto.HideDocumentRequest;
import com.clubee.server.modules.document.dto.RestoreDocumentRequest;
import com.clubee.server.modules.document.service.DocumentService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class DocumentController {

	private final DocumentService documentService;

	@GetMapping("/document-scopes")
	List<DocumentOwnerRef> listScopes(
			@PathVariable UUID clubId,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.listScopes(clubId, user.id());
	}

	@GetMapping("/documents")
	PageResponse<DocumentSummaryResponse> list(
			@PathVariable UUID clubId,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "false") boolean hidden,
			@RequestParam(required = false) String tag,
			@RequestParam(required = false) UUID termId,
			@RequestParam(required = false) String ownerType,
			@RequestParam(required = false) UUID ownerId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.list(clubId, user.id(), q, hidden, tag, termId, ownerType, ownerId, page, size);
	}

	@PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	DocumentDetailResponse upload(
			@PathVariable UUID clubId,
			@RequestPart(value = "file", required = false) MultipartFile file,
			@RequestParam(required = false) String title,
			@RequestParam(required = false) String description,
			@RequestParam(required = false) String ownerType,
			@RequestParam(required = false) UUID ownerId,
			@RequestParam(required = false) UUID termId,
			@RequestParam(required = false) List<String> tags,
			@RequestParam(required = false) String visibility,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.upload(
			clubId, user.id(), file, title, description, ownerType, ownerId, termId, tags, visibility);
	}

	@GetMapping("/documents/facets")
	DocumentFacetsResponse facets(
			@PathVariable UUID clubId,
			@RequestParam(defaultValue = "false") boolean hidden,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.facets(clubId, user.id(), hidden);
	}

	@GetMapping("/documents/{documentId}")
	DocumentDetailResponse get(
			@PathVariable UUID clubId,
			@PathVariable UUID documentId,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.get(clubId, documentId, user.id());
	}

	@GetMapping("/documents/{documentId}/file")
	ResponseEntity<byte[]> downloadCurrent(
			@PathVariable UUID clubId,
			@PathVariable UUID documentId,
			@AuthenticationPrincipal CurrentUser user) {
		return fileResponse(documentService.downloadCurrent(clubId, documentId, user.id()));
	}

	@PostMapping(value = "/documents/{documentId}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	DocumentDetailResponse uploadVersion(
			@PathVariable UUID clubId,
			@PathVariable UUID documentId,
			@RequestPart(value = "file", required = false) MultipartFile file,
			@RequestParam(required = false) String note,
			@RequestParam(required = false) Long version,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.uploadVersion(clubId, documentId, user.id(), file, note, version);
	}

	@GetMapping("/documents/{documentId}/versions/{versionNumber}/file")
	ResponseEntity<byte[]> downloadVersion(
			@PathVariable UUID clubId,
			@PathVariable UUID documentId,
			@PathVariable int versionNumber,
			@AuthenticationPrincipal CurrentUser user) {
		return fileResponse(documentService.downloadVersion(clubId, documentId, versionNumber, user.id()));
	}

	@PostMapping("/documents/{documentId}/hiding")
	DocumentDetailResponse hide(
			@PathVariable UUID clubId,
			@PathVariable UUID documentId,
			@RequestBody(required = false) HideDocumentRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.hide(clubId, documentId, user.id(), request);
	}

	@PostMapping("/documents/{documentId}/restoration")
	DocumentDetailResponse restore(
			@PathVariable UUID clubId,
			@PathVariable UUID documentId,
			@RequestBody(required = false) RestoreDocumentRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return documentService.restore(clubId, documentId, user.id(), request);
	}

	private static ResponseEntity<byte[]> fileResponse(DownloadedDocumentFile file) {
		ContentDisposition disposition = ContentDisposition.attachment()
			.filename(file.fileName(), StandardCharsets.UTF_8)
			.build();
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_TYPE, file.contentType())
			.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
			.cacheControl(CacheControl.noStore())
			.body(file.content());
	}

}
