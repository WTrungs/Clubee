package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.task.dto.CreateTaskCommentRequest;
import com.clubee.server.modules.task.dto.TaskCommentListResponse;
import com.clubee.server.modules.task.dto.TaskCommentResponse;
import com.clubee.server.modules.task.dto.TaskFileRef;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskAttachment;
import com.clubee.server.modules.task.entity.TaskAttachmentKind;
import com.clubee.server.modules.task.entity.TaskComment;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.TaskAttachmentRepository;
import com.clubee.server.modules.task.repository.TaskCommentRepository;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class TaskCommentService {

	private static final int COMMENT_MAX = 2000;

	private static final int COMMENT_FILES_MAX = 5;

	private static final long MAX_FILE_BYTES = 15L * 1024 * 1024;

	private static final Map<String, String> ALLOWED_EXTENSIONS = Map.of(
		".jpg", "image/jpeg",
		".jpeg", "image/jpeg",
		".png", "image/png",
		".pdf", "application/pdf",
		".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
		".xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
		".pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");

	private final TaskRepository taskRepository;

	private final TaskCommentRepository commentRepository;

	private final TaskAttachmentRepository attachmentRepository;

	private final FileStorage fileStorage;

	private final TaskService taskService;

	private final TaskGuard guard;

	private final TaskNotices notices;

	private final Clock clock;

	@Transactional(readOnly = true)
	public TaskCommentListResponse listComments(UUID clubId, UUID taskId, UUID viewerId) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, viewerId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Set<UUID> collabs = taskService.activeCollaboratorsOf(taskId);
		if (!guard.canViewTask(task, viewerId, collabs)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.view");
		}
		List<TaskComment> comments = commentRepository.findByTaskIdOrderByCreatedAtAscIdAsc(taskId);
		List<UUID> commentIds = comments.stream().map(TaskComment::getId).toList();
		Map<UUID, List<TaskFileRef>> filesByComment = new HashMap<>();
		if (!commentIds.isEmpty()) {
			for (TaskAttachment att : attachmentRepository.findByCommentIdInOrderByCreatedAtAscIdAsc(commentIds)) {
				filesByComment.computeIfAbsent(att.getCommentId(), k -> new ArrayList<>())
					.add(new TaskFileRef(att.getId(), att.getFileName(), att.getSizeBytes(), att.getContentType()));
			}
		}
		Set<UUID> peopleIds = new HashSet<>();
		for (TaskComment c : comments) {
			peopleIds.add(c.getAuthorId());
			if (c.getHiddenBy() != null) {
				peopleIds.add(c.getHiddenBy());
			}
		}
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(peopleIds);
		String blocker = commentBlocker(task);
		boolean canComment = blocker == null && isParticipant(task, viewerId, collabs);
		List<TaskCommentResponse> items = comments.stream()
			.map(c -> toResponse(c, task, viewerId, blocker, filesByComment.getOrDefault(c.getId(), List.of()), people))
			.toList();
		return new TaskCommentListResponse(items, canComment);
	}

	@Transactional
	public TaskCommentResponse createComment(UUID clubId, UUID taskId, UUID actorId, CreateTaskCommentRequest request) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, actorId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, actorId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Set<UUID> collabs = taskService.activeCollaboratorsOf(taskId);
		if (!guard.canViewTask(task, actorId, collabs) || !isParticipant(task, actorId, collabs)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.comment");
		}
		String blocker = commentBlocker(task);
		if (blocker != null) {
			throw new BusinessException(
				task.getStatus() == TaskStatus.CANCELLED ? ErrorCode.TASK_CANCELLED : ErrorCode.EVENT_READ_ONLY);
		}
		Map<String, String> errors = new LinkedHashMap<>();
		if (request.body().isEmpty() || request.body().length() > COMMENT_MAX) {
			errors.put("body", "Bình luận cần từ 1 đến 2000 ký tự.");
		}
		Set<UUID> attIds = new LinkedHashSet<>(request.attachmentIds());
		if (attIds.size() > COMMENT_FILES_MAX) {
			errors.put("attachmentIds", "Đính kèm tối đa 5 tệp.");
		}
		List<TaskAttachment> attachments = List.of();
		if (!attIds.isEmpty()) {
			attachments = attachmentRepository.findByIdInAndTaskIdAndUploadedByAndKind(
				attIds, taskId, actorId, TaskAttachmentKind.PENDING);
			if (attachments.size() != attIds.size()) {
				errors.put("attachmentIds", "Tệp đính kèm không hợp lệ; tải tệp lên lại.");
			}
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}
		TaskComment saved = commentRepository.save(TaskComment.create(taskId, actorId, request.body()));
		List<TaskFileRef> refs = new ArrayList<>();
		for (TaskAttachment att : attachments) {
			att.attachToComment(saved.getId());
			attachmentRepository.save(att);
			refs.add(new TaskFileRef(att.getId(), att.getFileName(), att.getSizeBytes(), att.getContentType()));
		}
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(List.of(actorId));
		notices.commented(task, collabs, people.getOrDefault(actorId, new TaskPersonRef(actorId, "")).fullName(),
			request.body(), actorId);
		return toResponse(saved, task, actorId, null, refs, people);
	}

	@Transactional
	public TaskCommentResponse hideComment(UUID clubId, UUID taskId, UUID commentId, UUID actorId) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, actorId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, actorId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		TaskComment comment = commentRepository.findByIdAndTaskId(commentId, taskId)
			.orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
		Set<UUID> collabs = taskService.activeCollaboratorsOf(taskId);
		if (!guard.canViewTask(task, actorId, collabs)
				|| (!comment.getAuthorId().equals(actorId) && !task.getAssignerId().equals(actorId))) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.hideComment");
		}
		if (comment.isHidden()) {
			throw new BusinessException(ErrorCode.COMMENT_HIDDEN);
		}
		if (commentBlocker(task) != null) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		comment.hide(actorId, Instant.now(clock));
		commentRepository.save(comment);
		Map<UUID, TaskPersonRef> people = guard.personRefsOf(List.of(comment.getAuthorId(), actorId));
		return toResponse(comment, task, actorId, null, List.of(), people);
	}

	@Transactional
	public TaskFileRef uploadAttachment(UUID clubId, UUID taskId, UUID actorId, MultipartFile file) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, actorId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, actorId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Set<UUID> collabs = taskService.activeCollaboratorsOf(taskId);
		if (!isParticipant(task, actorId, collabs)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.comment");
		}
		if (guard.lockReasonOf(task) != null) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (file == null) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.task.attachment.missing");
		}
		if (file.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.task.attachment.empty");
		}
		if (file.getSize() > MAX_FILE_BYTES) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.task.attachment.tooLarge");
		}
		String fileName = sanitizeFileName(file.getOriginalFilename());
		String canonicalContentType = resolveAllowedContentType(fileName, file.getContentType());
		byte[] bytes = readBytes(file);
		UUID fileId = fileStorage.store(FileCategory.TASK_ATTACHMENT, actorId, canonicalContentType, bytes);
		TaskAttachment saved = attachmentRepository.save(TaskAttachment.upload(
			taskId, clubId, fileId, fileName, canonicalContentType, bytes.length, actorId));
		return new TaskFileRef(saved.getId(), saved.getFileName(), saved.getSizeBytes(), saved.getContentType());
	}

	@Transactional(readOnly = true)
	public DownloadedTaskAttachment downloadAttachment(UUID clubId, UUID taskId, UUID attachmentId, UUID viewerId) {
		Task task = taskRepository.findByIdAndClubId(taskId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.TASK_NOT_FOUND);
			});
		if (!guard.canAccessTaskClub(task, viewerId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Set<UUID> collabs = taskService.activeCollaboratorsOf(taskId);
		if (!guard.canViewTask(task, viewerId, collabs)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.task.forbidden.view");
		}
		TaskAttachment att = attachmentRepository.findByIdAndTaskId(attachmentId, taskId)
			.orElseThrow(() -> new BusinessException(ErrorCode.FILE_NOT_FOUND));
		if (att.getKind() == TaskAttachmentKind.PENDING) {
			throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
		}
		if (att.getKind() == TaskAttachmentKind.COMMENT) {
			TaskComment comment = att.getCommentId() == null ? null
				: commentRepository.findByIdAndTaskId(att.getCommentId(), taskId).orElse(null);
			if (comment == null || comment.isHidden()) {
				throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
			}
		}
		StoredFileContent content = fileStorage.load(FileCategory.TASK_ATTACHMENT, att.getFileId());
		return new DownloadedTaskAttachment(att.getFileName(), content.contentType(), content.content());
	}

	public record DownloadedTaskAttachment(String fileName, String contentType, byte[] content) {
	}

	private String commentBlocker(Task task) {
		String eventLock = guard.lockReasonOf(task);
		if (eventLock != null) {
			return eventLock;
		}
		if (task.getStatus() == TaskStatus.CANCELLED) {
			return "Công việc đã hủy nên không thể bình luận.";
		}
		return null;
	}

	private static boolean isParticipant(Task task, UUID userId, Set<UUID> collabs) {
		return task.getAssignerId().equals(userId)
			|| task.getOwnerId().equals(userId)
			|| collabs.contains(userId);
	}

	private static TaskCommentResponse toResponse(
			TaskComment comment,
			Task task,
			UUID viewerId,
			String blocker,
			List<TaskFileRef> files,
			Map<UUID, TaskPersonRef> people) {
		boolean canHide = !comment.isHidden() && blocker == null
			&& (comment.getAuthorId().equals(viewerId) || task.getAssignerId().equals(viewerId));
		TaskCommentResponse.HiddenInfo hiddenInfo = comment.isHidden()
			? new TaskCommentResponse.HiddenInfo(
				people.getOrDefault(comment.getHiddenBy(), new TaskPersonRef(comment.getHiddenBy(), "")),
				comment.getHiddenAt())
			: null;
		return new TaskCommentResponse(
			comment.getId(),
			people.getOrDefault(comment.getAuthorId(), new TaskPersonRef(comment.getAuthorId(), "")),
			comment.isHidden() ? null : comment.getBody(),
			comment.isHidden() ? List.of() : files,
			comment.getCreatedAt(),
			hiddenInfo,
			canHide ? List.of("HIDE") : List.of());
	}

	private static String resolveAllowedContentType(String fileName, String declared) {
		String lower = fileName.toLowerCase(Locale.ROOT);
		String matched = null;
		for (Map.Entry<String, String> entry : ALLOWED_EXTENSIONS.entrySet()) {
			if (lower.endsWith(entry.getKey())) {
				matched = entry.getValue();
				break;
			}
		}
		if (matched == null) {
			throw new BusinessException(ErrorCode.INVALID_FILE);
		}
		if (declared != null && !declared.isBlank()
				&& !"application/octet-stream".equals(declared)
				&& !declared.equals(matched)) {
			throw new BusinessException(ErrorCode.INVALID_FILE);
		}
		return matched;
	}

	private static String sanitizeFileName(String original) {
		if (original == null || original.isBlank()) {
			return "attachment";
		}
		String normalized = original.replace("\\", "/");
		int slash = normalized.lastIndexOf('/');
		String base = slash >= 0 ? normalized.substring(slash + 1) : normalized;
		return base.length() > 255 ? base.substring(0, 255) : base;
	}

	private static byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
