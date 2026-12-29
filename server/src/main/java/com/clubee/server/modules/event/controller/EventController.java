package com.clubee.server.modules.event.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.dto.EventDetailResponse;
import com.clubee.server.modules.event.dto.EventSummaryResponse;
import com.clubee.server.modules.event.dto.EventTransitionRequest;
import com.clubee.server.modules.event.dto.RescheduleEventRequest;
import com.clubee.server.modules.event.dto.StaffCandidateResponse;
import com.clubee.server.modules.event.service.EventCandidateService;
import com.clubee.server.modules.event.service.EventService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class EventController {

	private final EventService eventService;

	private final EventCandidateService candidateService;

	@GetMapping("/events")
	PageResponse<EventSummaryResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) List<String> status,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) UUID termId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return eventService.list(clubId, user.id(), status, q, termId, page, size);
	}

	@PostMapping("/events")
	@ResponseStatus(HttpStatus.CREATED)
	EventDetailResponse create(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestBody CreateEventRequest request) {
		return eventService.create(clubId, user.id(), request);
	}

	@GetMapping("/event-lead-candidates")
	List<StaffCandidateResponse> leadCandidates(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) String q) {
		return candidateService.listLeadCandidates(clubId, user.id(), q);
	}

	@GetMapping("/events/{eventId}")
	EventDetailResponse get(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId) {
		return eventService.get(clubId, eventId, user.id());
	}

	@PostMapping("/events/{eventId}/transitions")
	EventDetailResponse transition(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody EventTransitionRequest request) {
		return eventService.transition(clubId, eventId, user.id(), request);
	}

	@PostMapping("/events/{eventId}/reschedule")
	EventDetailResponse reschedule(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody RescheduleEventRequest request) {
		return eventService.reschedule(clubId, eventId, user.id(), request);
	}

	@PostMapping(value = "/events/{eventId}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	EventDetailResponse uploadCover(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(value = "file", required = false) MultipartFile file) {
		return eventService.uploadCover(clubId, eventId, user.id(), file);
	}

}
