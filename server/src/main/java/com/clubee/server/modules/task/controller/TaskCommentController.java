package com.clubee.server.modules.task.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.task.dto.CreateTaskCommentRequest;
import com.clubee.server.modules.task.dto.TaskCommentListResponse;
import com.clubee.server.modules.task.dto.TaskCommentResponse;
import com.clubee.server.modules.task.dto.TaskFileRef;
import com.clubee.server.modules.task.service.TaskCommentService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/clubs/{clubId}/tasks/{taskId}")
@RequiredArgsConstructor
public class TaskCommentController {

	private final TaskCommentService commentService;

	@GetMapping("/comments")
	TaskCommentListResponse listComments(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId) {
		return commentService.listComments(clubId, taskId, user.id());
	}

	@PostMapping("/comments")
	@ResponseStatus(HttpStatus.CREATED)
	TaskCommentResponse createComment(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId,
			@RequestBody CreateTaskCommentRequest request) {
		return commentService.createComment(clubId, taskId, user.id(), request);
	}

	@PostMapping("/comments/{commentId}/hiding")
	TaskCommentResponse hideComment(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId,
			@PathVariable UUID commentId) {
		return commentService.hideComment(clubId, taskId, commentId, user.id());
	}

	@PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	TaskFileRef uploadAttachment(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId,
			@RequestParam(value = "file", required = false) MultipartFile file) {
		return commentService.uploadAttachment(clubId, taskId, user.id(), file);
	}

	@GetMapping("/attachments/{attachmentId}/file")
	ResponseEntity<byte[]> downloadAttachment(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId,
			@PathVariable UUID attachmentId) {
		TaskCommentService.DownloadedTaskAttachment downloaded = commentService
			.downloadAttachment(clubId, taskId, attachmentId, user.id());
		ContentDisposition disposition = ContentDisposition.attachment()
			.filename(downloaded.fileName(), StandardCharsets.UTF_8)
			.build();
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_TYPE, downloaded.contentType())
			.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
			.body(downloaded.content());
	}

}
