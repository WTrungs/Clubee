package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.FileRefResponse;
import com.clubee.server.modules.finance.service.AttachmentService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/clubs/{clubId}/transaction-attachments")
@RequiredArgsConstructor
public class AttachmentController {

	private final AttachmentService attachmentService;

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	FileRefResponse upload(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(name = "file", required = false) MultipartFile file) {
		return attachmentService.upload(clubId, user.id(), file);
	}

}
