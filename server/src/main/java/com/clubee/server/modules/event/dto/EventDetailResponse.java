package com.clubee.server.modules.event.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventDetailResponse(
		UUID id,
		UUID clubId,
		String name,
		String coverUrl,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		Integer capacity,
		int confirmedCount,
		int waitlistCount,
		Integer attendedCount,
		Instant registrationDeadline,
		boolean openToGuests,
		boolean publicActivity,
		String status,
		EventPersonRef lead,
		MyEventRegistrationResponse myRegistration,
		boolean actionRequired,
		String description,
		String onlineUrl,
		EventPersonRef proposer,
		EventPersonRef approver,
		String rejectionReason,
		String cancellationReason,
		boolean staffSignupOpen,
		List<String> allowedActions,
		long version,
		Instant createdAt,
		String statusBeforeCancel,
		UUID fundId,
		String fundStatus,
		Integer openAdvanceCount,
		ScheduleChangeResponse lastScheduleChange,
		CoHostClubRef viewingAsCoHost) {

}
