package com.clubee.server.modules.task.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.task.dto.TaskFacetsResponse;
import com.clubee.server.modules.task.dto.TaskSummaryResponse;
import com.clubee.server.modules.task.service.TaskService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/tasks")
@RequiredArgsConstructor
public class MyTaskController {

	private final TaskService taskService;

	@GetMapping("/facets")
	TaskFacetsResponse facets(@AuthenticationPrincipal CurrentUser user) {
		return taskService.myTaskFacets(user.id());
	}

	@GetMapping
	PageResponse<TaskSummaryResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) List<String> status,
			@RequestParam(required = false) List<String> priority,
			@RequestParam(required = false) String due,
			@RequestParam(required = false) UUID clubId,
			@RequestParam(required = false) UUID eventId,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return taskService.listMyTasks(user.id(), status, priority, due, clubId, eventId, q, page, size);
	}

}
