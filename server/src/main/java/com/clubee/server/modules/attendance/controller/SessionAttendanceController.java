package com.clubee.server.modules.attendance.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCodeResponse;
import com.clubee.server.modules.attendance.service.SessionQrService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/sessions/{sessionId}/attendance")
@RequiredArgsConstructor
public class SessionAttendanceController {

	private final SessionQrService qrService;

	@GetMapping("/code")
	ResponseEntity<AttendanceCodeResponse> code(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId) {
		AttendanceCodeResponse body = qrService.currentCode(clubId, sessionId, user.id());
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
	}

	@PostMapping("/check-ins")
	ResponseEntity<AttendanceCheckInResponse> checkIn(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestBody AttendanceCheckInRequest request) {
		AttendanceCheckInResponse body = qrService.checkIn(clubId, sessionId, user.id(), request);
		HttpStatus status = body.alreadyRecorded() ? HttpStatus.OK : HttpStatus.CREATED;
		return ResponseEntity.status(status).body(body);
	}

}
