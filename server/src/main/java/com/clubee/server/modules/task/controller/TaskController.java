package com.clubee.server.modules.task.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.task.dto.ClubTaskFacetsResponse;
import com.clubee.server.modules.task.dto.CreateTaskRequest;
import com.clubee.server.modules.task.dto.TaskDetailResponse;
import com.clubee.server.modules.task.dto.TaskScopeOptionResponse;
import com.clubee.server.modules.task.dto.TaskSummaryResponse;
import com.clubee.server.modules.task.dto.TaskTimelineResponse;
import com.clubee.server.modules.task.dto.TaskTransitionRequest;
import com.clubee.server.modules.task.dto.TimelineExportRequest;
import com.clubee.server.modules.task.dto.UpdateTaskRequest;
import com.clubee.server.modules.task.dto.WorkloadResponse;
import com.clubee.server.modules.task.dto.WorkloadScopeResponse;
import com.clubee.server.modules.task.service.TaskService;
import com.clubee.server.modules.task.service.TaskWorkloadService;
import com.clubee.server.modules.task.service.TimelineExportService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class TaskController {

	private final TaskService taskService;

	private final TaskWorkloadService workloadService;

	private final TimelineExportService timelineExportService;

	@GetMapping("/tasks")
	PageResponse<TaskSummaryResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) List<String> status,
			@RequestParam(required = false) List<String> priority,
			@RequestParam(required = false) String due,
			@RequestParam(required = false) UUID eventId,
			@RequestParam(required = false) UUID departmentId,
			@RequestParam(required = false) UUID assigneeId,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return taskService.listClubTasks(clubId, user.id(), status, priority, due, eventId, departmentId,
			assigneeId, q, page, size);
	}

	@PostMapping("/tasks")
	@ResponseStatus(HttpStatus.CREATED)
	TaskDetailResponse create(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestBody CreateTaskRequest request) {
		return taskService.create(clubId, user.id(), request);
	}

	@GetMapping("/task-scopes")
	List<TaskScopeOptionResponse> scopes(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId) {
		return taskService.listAssignableScopes(clubId, user.id());
	}

	@GetMapping("/task-facets")
	ClubTaskFacetsResponse facets(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId) {
		return taskService.clubTaskFacets(clubId, user.id());
	}

	@GetMapping("/tasks/{taskId}")
	TaskDetailResponse get(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId) {
		return taskService.get(clubId, taskId, user.id());
	}

	@PatchMapping("/tasks/{taskId}")
	TaskDetailResponse update(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId,
			@RequestBody UpdateTaskRequest request) {
		return taskService.update(clubId, taskId, user.id(), request);
	}

	@PostMapping("/tasks/{taskId}/transitions")
	TaskDetailResponse transition(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID taskId,
			@RequestBody TaskTransitionRequest request) {
		return taskService.transition(clubId, taskId, user.id(), request);
	}

	@GetMapping("/workload-scopes")
	List<WorkloadScopeResponse> workloadScopes(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId) {
		return workloadService.listScopes(clubId, user.id());
	}

	@GetMapping("/workload")
	WorkloadResponse workload(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) String scopeType,
			@RequestParam(required = false) UUID scopeId) {
		return workloadService.getWorkload(clubId, user.id(), scopeType, scopeId);
	}

	@GetMapping("/task-timeline")
	TaskTimelineResponse timeline(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) String scopeType,
			@RequestParam(required = false) UUID scopeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return workloadService.getTimeline(clubId, user.id(), scopeType, scopeId, from, to);
	}

	@GetMapping("/task-timeline/export")
	ResponseEntity<byte[]> exportTimeline(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) String format,
			@RequestParam(required = false) String scopeType,
			@RequestParam(required = false) UUID scopeId,
			@RequestParam(required = false) String from,
			@RequestParam(required = false) String to,
			@RequestParam(defaultValue = "OPEN") String status,
			@RequestParam(required = false) UUID ownerId,
			@RequestParam(defaultValue = "false") boolean overdue) {
		return ExportResponses.attachment(timelineExportService.export(clubId, user.id(),
			new TimelineExportRequest(format, scopeType, scopeId, from, to, status, ownerId, overdue)));
	}

}
