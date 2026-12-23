package com.clubee.server.modules.attendance.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.attendance.dto.AttendanceCandidateResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCodeResponse;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.dto.CloseAttendanceRequest;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.service.AttendanceExportService;
import com.clubee.server.modules.attendance.service.SessionAttendanceService;
import com.clubee.server.modules.attendance.service.SessionQrService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/sessions/{sessionId}/attendance")
@RequiredArgsConstructor
public class SessionAttendanceController {

	private final SessionQrService qrService;

	private final SessionAttendanceService attendanceService;

	private final AttendanceExportService exportService;

	@GetMapping
	AttendanceSheetResponse sheet(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return attendanceService.getSheet(clubId, sessionId, user.id(), q, status, page, size);
	}

	@GetMapping("/export")
	ResponseEntity<byte[]> export(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestParam(defaultValue = "ALL") String status,
			@RequestParam(required = false) String format) {
		return ExportResponses.attachment(exportService.exportSession(clubId, sessionId, user.id(), format, status));
	}

	@PutMapping("/records/{userId}")
	AttendanceRowResponse markOrEdit(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@PathVariable UUID userId,
			@RequestBody MarkAttendanceRequest request) {
		return attendanceService.markOrEdit(clubId, sessionId, userId, user.id(), request);
	}

	@PostMapping("/transitions")
	AttendanceSheetResponse close(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestBody CloseAttendanceRequest request) {
		return attendanceService.closeAttendance(clubId, sessionId, user.id(), request);
	}

	@GetMapping("/candidates")
	List<AttendanceCandidateResponse> candidates(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestParam(required = false) String q) {
		return attendanceService.listCandidates(clubId, sessionId, user.id(), q);
	}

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
