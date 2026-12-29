package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.EventProvisioning;
import com.clubee.server.modules.event.entity.CancelKind;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.entity.StaffSignupRequest;
import com.clubee.server.modules.event.entity.StaffSignupStatus;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.StaffSignupRequestRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventProvisioningService implements EventProvisioning {

	private final EventRepository eventRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final EventStaffRepository staffRepository;

	private final StaffSignupRequestRepository signupRepository;

	private final EventRegistrationRepository registrationRepository;

	private final EventCoHostRepository coHostRepository;

	@Override
	@Transactional
	public UUID createEventIfMissing(SeedEvent spec) {
		Optional<Event> existing = eventRepository.findByClubIdOrderByStartAtDescIdDesc(spec.clubId()).stream()
			.filter(e -> e.getName().equalsIgnoreCase(spec.name()))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		EventStatus targetStatus = EventStatus.valueOf(spec.status());
		EventStatus initialStatus = targetStatus == EventStatus.CANCELLED ? EventStatus.REGISTRATION_OPEN : targetStatus;
		Event event = Event.create(
			spec.clubId(),
			spec.clubName(),
			spec.name(),
			spec.description(),
			spec.startAt(),
			spec.endAt(),
			EventFormat.valueOf(spec.format()),
			spec.location(),
			spec.onlineUrl(),
			spec.capacity(),
			spec.registrationDeadline(),
			spec.openToGuests(),
			spec.publicActivity(),
			initialStatus,
			spec.proposerId(),
			spec.approverId(),
			spec.leadAccountId());
		event.setStaffSignupOpen(spec.staffSignupOpen());
		if (targetStatus == EventStatus.CANCELLED) {
			event.cancel(spec.cancellationReason() != null ? spec.cancellationReason() : "Hủy do thời tiết xấu.");
		}
		return eventRepository.saveAndFlush(event).getId();
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasCover(UUID eventId) {
		return eventRepository.findById(eventId).map(e -> e.getCoverFileId() != null).orElse(false);
	}

	@Override
	@Transactional
	public void attachCover(UUID eventId, UUID coverFileId) {
		if (coverFileId == null) {
			return;
		}
		eventRepository.findById(eventId).ifPresent(event -> {
			if (event.getCoverFileId() == null) {
				event.changeCover(coverFileId);
				eventRepository.saveAndFlush(event);
			}
		});
	}

	@Override
	@Transactional
	public UUID createSubcommitteeIfMissing(UUID eventId, UUID clubId, String name, String description, Integer quota,
		UUID leadAccountId) {
		Optional<EventSubcommittee> existing = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId)
			.stream()
			.filter(sc -> sc.getName().equalsIgnoreCase(name))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		EventSubcommittee sub = EventSubcommittee.create(eventId, clubId, name, description, quota);
		if (leadAccountId != null) {
			sub.assignLead(leadAccountId);
		}
		return subcommitteeRepository.save(sub).getId();
	}

	@Override
	@Transactional
	public void addStaffIfMissing(UUID eventId, UUID subcommitteeId, UUID accountId, String kind, UUID sourceClubId,
		Instant joinedAt) {
		if (staffRepository.findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(subcommitteeId, accountId).isPresent()) {
			return;
		}
		EventStaffKind staffKind = EventStaffKind.valueOf(kind);
		EventStaff staff = staffKind == EventStaffKind.CO_HOST
			? EventStaff.joinCoHost(eventId, subcommitteeId, accountId, sourceClubId, false, joinedAt)
			: EventStaff.join(eventId, subcommitteeId, accountId, staffKind, false, joinedAt);
		staffRepository.save(staff);
	}

	@Override
	@Transactional
	public void addStaffSignupIfMissing(UUID eventId, UUID subcommitteeId, UUID accountId, String note, String status,
		UUID decidedBy, Instant decidedAt, String reason) {
		StaffSignupStatus target = StaffSignupStatus.valueOf(status);
		boolean exists = signupRepository.findBySubcommitteeIdAndAccountIdAndStatus(subcommitteeId, accountId, target)
			.isPresent();
		if (exists) {
			return;
		}
		StaffSignupRequest req = StaffSignupRequest.create(eventId, subcommitteeId, accountId, note);
		if (target == StaffSignupStatus.APPROVED) {
			req.approve(decidedBy, decidedAt);
		}
		else if (target == StaffSignupStatus.REJECTED) {
			req.reject(decidedBy, decidedAt, reason);
		}
		signupRepository.save(req);
	}

	@Override
	@Transactional
	public UUID addMemberRegistrationIfMissing(UUID eventId, UUID clubId, UUID accountId, String status,
		Instant registeredAt, Instant reconfirmDeadline, String cancelKind, Instant cancelledAt) {
		EventRegistrationStatus target = EventRegistrationStatus.valueOf(status);
		if (target != EventRegistrationStatus.CANCELLED) {
			Optional<EventRegistration> existing = registrationRepository.findActiveMember(eventId, accountId);
			if (existing.isPresent()) {
				return existing.get().getId();
			}
		}
		else {
			boolean hasCancelled = registrationRepository.findByEventIdAndStatusOrderByRegisteredAtAscIdAsc(eventId,
				EventRegistrationStatus.CANCELLED).stream()
				.anyMatch(r -> accountId.equals(r.getAccountId()));
			if (hasCancelled) {
				return registrationRepository.findByEventIdAndStatusOrderByRegisteredAtAscIdAsc(eventId,
					EventRegistrationStatus.CANCELLED).stream()
					.filter(r -> accountId.equals(r.getAccountId()))
					.findFirst().get().getId();
			}
		}
		EventRegistrationStatus initial = (target == EventRegistrationStatus.RECONFIRM_PENDING
			|| target == EventRegistrationStatus.CANCELLED) ? EventRegistrationStatus.CONFIRMED : target;
		EventRegistration reg = EventRegistration.forMember(eventId, clubId, accountId, initial, registeredAt);
		if (target == EventRegistrationStatus.RECONFIRM_PENDING) {
			reg.requireReconfirmation(reconfirmDeadline);
		}
		else if (target == EventRegistrationStatus.CANCELLED) {
			reg.cancel(cancelKind == null ? CancelKind.SELF : CancelKind.valueOf(cancelKind), cancelledAt);
		}
		return registrationRepository.save(reg).getId();
	}

	@Override
	@Transactional
	public UUID addGuestRegistrationIfMissing(UUID eventId, UUID clubId, String fullName, String email, String phone,
		String guestCode, String status, Instant registeredAt) {
		Optional<EventRegistration> existing = registrationRepository.findByGuestCode(guestCode);
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		EventRegistration reg = EventRegistration.forGuest(eventId, clubId, fullName, email, phone, guestCode,
			EventRegistrationStatus.valueOf(status), registeredAt);
		return registrationRepository.save(reg).getId();
	}

	@Override
	@Transactional
	public void addCoHostIfMissing(UUID eventId, UUID hostClubId, UUID coHostClubId, String coHostClubName,
		String message, UUID invitedBy, Instant invitedAt, String status, UUID decidedBy, Instant decidedAt,
		String decisionNote) {
		boolean exists = coHostRepository.findByEventIdOrderByInvitedAtDescIdDesc(eventId).stream()
			.anyMatch(ch -> ch.getCoHostClubId().equals(coHostClubId));
		if (exists) {
			return;
		}
		EventCoHost coHost = EventCoHost.invite(eventId, hostClubId, coHostClubId, coHostClubName, message, invitedBy,
			invitedAt);
		EventCoHostStatus target = EventCoHostStatus.valueOf(status);
		if (target == EventCoHostStatus.ACCEPTED) {
			coHost.accept(decidedBy, decisionNote, decidedAt);
		}
		else if (target == EventCoHostStatus.DECLINED) {
			coHost.decline(decidedBy, decisionNote, decidedAt);
		}
		coHostRepository.saveAndFlush(coHost);
	}

}
