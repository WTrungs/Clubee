package com.clubee.server.modules.org.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.org.dto.CloseDepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentResponse;
import com.clubee.server.modules.org.dto.UpdateDepartmentRequest;
import com.clubee.server.modules.org.service.DepartmentService;
import java.util.List;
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
@RequestMapping("/clubs/{clubId}/departments")
@RequiredArgsConstructor
public class DepartmentController {

	private final DepartmentService service;

	@GetMapping
	List<DepartmentResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@RequestParam(required = false) String status) {
		return service.list(clubId, user.id(), status);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	DepartmentResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@RequestBody DepartmentRequest request) {
		return service.create(clubId, user.id(), request);
	}

	@PatchMapping("/{departmentId}")
	DepartmentResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID departmentId, @RequestBody UpdateDepartmentRequest request) {
		return service.update(clubId, user.id(), departmentId, request);
	}

	@PostMapping("/{departmentId}/transitions")
	DepartmentResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID departmentId, @RequestBody CloseDepartmentRequest request) {
		return service.transition(clubId, user.id(), departmentId, request);
	}

}
