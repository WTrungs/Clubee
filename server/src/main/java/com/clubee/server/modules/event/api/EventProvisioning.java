package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.UUID;

public interface EventProvisioning {

	UUID createEventIfMissing(SeedEvent spec);

	boolean hasCover(UUID eventId);

	void attachCover(UUID eventId, UUID coverFileId);

	UUID createSubcommitteeIfMissing(UUID eventId, UUID clubId, String name, String description, Integer quota,
		UUID leadAccountId);

	void addStaffIfMissing(UUID eventId, UUID subcommitteeId, UUID accountId, String kind, UUID sourceClubId,
		Instant joinedAt);

	void addStaffSignupIfMissing(UUID eventId, UUID subcommitteeId, UUID accountId, String note, String status,
		UUID decidedBy, Instant decidedAt, String reason);

	UUID addMemberRegistrationIfMissing(UUID eventId, UUID clubId, UUID accountId, String status, Instant registeredAt,
		Instant reconfirmDeadline, String cancelKind, Instant cancelledAt);

	UUID addGuestRegistrationIfMissing(UUID eventId, UUID clubId, String fullName, String email, String phone,
		String guestCode, String status, Instant registeredAt);

	void addCoHostIfMissing(UUID eventId, UUID hostClubId, UUID coHostClubId, String coHostClubName, String message,
		UUID invitedBy, Instant invitedAt, String status, UUID decidedBy, Instant decidedAt, String decisionNote);

	record SeedEvent(
		UUID clubId,
		String clubName,
		String name,
		String description,
		Instant startAt,
		Instant endAt,
		String format,
		String location,
		String onlineUrl,
		Integer capacity,
		Instant registrationDeadline,
		boolean openToGuests,
		boolean publicActivity,
		String status,
		UUID proposerId,
		UUID approverId,
		UUID leadAccountId,
		boolean staffSignupOpen,
		String cancellationReason) {
	}

}
