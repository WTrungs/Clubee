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
import com.clubee.server.modules.attendance.dto.GuestCheckInRequest;
import com.clubee.server.modules.attendance.dto.GuestRegistrationRowResponse;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.service.AttendanceExportService;
import com.clubee.server.modules.attendance.service.EventAttendanceService;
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
@RequestMapping("/clubs/{clubId}/events/{eventId}")
@RequiredArgsConstructor
public class EventAttendanceController {

	private final EventAttendanceService attendanceService;

	private final AttendanceExportService exportService;

	@GetMapping("/attendance")
	AttendanceSheetResponse sheet(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String day,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return attendanceService.getSheet(clubId, eventId, user.id(), day, q, status, page, size);
	}

	@GetMapping("/attendance/export")
	ResponseEntity<byte[]> export(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String day,
			@RequestParam(defaultValue = "ALL") String status,
			@RequestParam(required = false) String format) {
		return ExportResponses.attachment(
			exportService.exportEvent(clubId, eventId, user.id(), day, format, status));
	}

	@PutMapping("/attendance/records/{userId}")
	AttendanceRowResponse markOrEdit(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID userId,
			@RequestBody MarkAttendanceRequest request) {
		return attendanceService.markOrEdit(clubId, eventId, userId, user.id(), request);
	}

	@GetMapping("/attendance/candidates")
	List<AttendanceCandidateResponse> candidates(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String day,
			@RequestParam(required = false) String q) {
		return attendanceService.listCandidates(clubId, eventId, user.id(), day, q);
	}

	@GetMapping("/attendance/code")
	ResponseEntity<AttendanceCodeResponse> code(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String day) {
		AttendanceCodeResponse body = attendanceService.currentCode(clubId, eventId, user.id(), day);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
	}

	@PostMapping("/attendance/check-ins")
	ResponseEntity<AttendanceCheckInResponse> checkIn(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody AttendanceCheckInRequest request) {
		AttendanceCheckInResponse body = attendanceService.checkIn(clubId, eventId, user.id(), request);
		HttpStatus status = body.alreadyRecorded() ? HttpStatus.OK : HttpStatus.CREATED;
		return ResponseEntity.status(status).body(body);
	}

	@PostMapping("/attendance/transitions")
	AttendanceSheetResponse close(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody CloseAttendanceRequest request) {
		return attendanceService.closeAttendance(clubId, eventId, user.id(), request);
	}

	@GetMapping("/guest-registrations")
	List<GuestRegistrationRowResponse> listGuests(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) String day) {
		return attendanceService.listGuestRegistrations(clubId, eventId, user.id(), q, day);
	}

	@PostMapping("/guest-registrations/{registrationId}/check-ins")
	GuestRegistrationRowResponse checkInGuest(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID registrationId,
			@RequestBody GuestCheckInRequest request) {
		return attendanceService.checkInGuest(clubId, eventId, registrationId, user.id(), request);
	}

}
