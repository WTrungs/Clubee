package com.clubee.server.modules.attendance.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.attendance.dto.AbsenceDecisionRequest;
import com.clubee.server.modules.attendance.dto.AbsenceRequestRowResponse;
import com.clubee.server.modules.attendance.dto.CreateAbsenceRequestDto;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.WithdrawAbsenceRequest;
import com.clubee.server.modules.attendance.service.AbsenceRequestService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/sessions/{sessionId}/absence-requests")
@RequiredArgsConstructor
public class AbsenceRequestController {

	private final AbsenceRequestService absenceService;

	@GetMapping
	List<AbsenceRequestRowResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId) {
		return absenceService.list(clubId, sessionId, user.id());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	SessionDetailResponse submit(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestBody CreateAbsenceRequestDto request) {
		return absenceService.submit(clubId, sessionId, user.id(), request);
	}

	@PostMapping("/{requestId}/withdrawal")
	SessionDetailResponse withdraw(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@PathVariable UUID requestId,
			@RequestBody(required = false) WithdrawAbsenceRequest request) {
		return absenceService.withdraw(clubId, sessionId, requestId, user.id(), request);
	}

	@PostMapping("/{requestId}/decision")
	AbsenceRequestRowResponse decide(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@PathVariable UUID requestId,
			@RequestBody AbsenceDecisionRequest request) {
		return absenceService.decide(clubId, sessionId, requestId, user.id(), request);
	}

}
