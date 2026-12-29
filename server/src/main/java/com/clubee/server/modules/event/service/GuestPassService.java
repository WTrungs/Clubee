package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubBrand;
import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.event.dto.GuestPassResponse;
import com.clubee.server.modules.event.dto.GuestRegistrationRequest;
import com.clubee.server.modules.event.dto.PublicEventDetailResponse;
import com.clubee.server.modules.event.entity.CancelKind;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GuestPassService {

	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9,10}$");

	private static final SecureRandom RANDOM = new SecureRandom();

	private final EventRepository eventRepository;

	private final EventRegistrationRepository registrationRepository;

	private final EventRegistrationService registrationService;

	private final EventGuard guard;

	private final ClubDirectoryQuery clubDirectoryQuery;

	private final MailOutbox mailOutbox;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PublicEventDetailResponse getPublicEvent(UUID eventId) {
		Instant now = Instant.now(clock);
		Event event = eventRepository.findById(eventId)
			.filter(Event::isOpenToGuests)
			.filter(e -> {
				EventStatus eff = e.effectiveStatus(now);
				return eff == EventStatus.REGISTRATION_OPEN || eff == EventStatus.ONGOING;
			})
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		ClubBrand club = clubDirectoryQuery.findBrand(event.getClubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));

		List<EventRegistration> active = registrationRepository.findActiveByEventId(eventId);
		int confirmed = (int) active.stream().filter(r -> r.getStatus().holdsSeat()).count();
		int waitlist = (int) active.stream().filter(r -> r.getStatus() == EventRegistrationStatus.WAITLISTED).count();
		Integer seatsLeft = event.getCapacity() == null ? null : Math.max(0, event.getCapacity() - confirmed);
		String coverUrl = event.getCoverFileId() == null
			? null
			: "/api/v1/public/events/" + event.getId() + "/cover?v=" + event.getCoverFileId();
		return new PublicEventDetailResponse(
			event.getId(), event.getClubId(), event.getClubName(), club.shortName(), club.logoUrl(), event.getName(),
			event.getDescription(), coverUrl, event.getStartAt(), event.getEndAt(), event.getFormat().name(),
			event.getLocation(), event.getOnlineUrl(), event.getCapacity(), seatsLeft, confirmed, waitlist,
			event.getRegistrationDeadline(), event.effectiveStatus(now).name(), event.isRegistrationOpen(now));
	}

	@Transactional
	public GuestPassResponse registerGuest(UUID eventId, GuestRegistrationRequest request) {
		Instant now = Instant.now(clock);
		Event event = eventRepository.findByIdForUpdate(eventId)
			.filter(Event::isOpenToGuests)
			.filter(e -> {
				EventStatus eff = e.effectiveStatus(now);
				return eff == EventStatus.REGISTRATION_OPEN || eff == EventStatus.ONGOING;
			})
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));

		Map<String, String> errors = new LinkedHashMap<>();
		if (request.fullName().length() < 2 || request.fullName().length() > 100) {
			errors.put("fullName", "Họ tên từ 2 đến 100 ký tự.");
		}
		if (request.email() == null && request.phone() == null) {
			errors.put("email", "Nhập ít nhất email hoặc số điện thoại.");
		}
		if (request.email() != null && !EMAIL_PATTERN.matcher(request.email()).matches()) {
			errors.put("email", "Email không hợp lệ.");
		}
		if (request.phone() != null && !PHONE_PATTERN.matcher(request.phone()).matches()) {
			errors.put("phone", "Số điện thoại gồm 10–11 chữ số, bắt đầu bằng 0.");
		}

		List<EventRegistration> active = registrationRepository.findActiveByEventId(eventId);
		boolean duplicate = active.stream().anyMatch(r ->
			(request.email() != null && request.email().equalsIgnoreCase(r.getGuestEmail()))
				|| (request.phone() != null && request.phone().equals(r.getGuestPhone())));
		if (duplicate) {
			throw new BusinessException(ErrorCode.ALREADY_REGISTERED);
		}
		if (!event.isRegistrationOpen(now)) {
			throw new BusinessException(ErrorCode.REGISTRATION_CLOSED);
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		long taken = active.stream().filter(r -> r.getStatus().holdsSeat()).count();
		EventRegistrationStatus status = event.getCapacity() == null || taken < event.getCapacity()
			? EventRegistrationStatus.CONFIRMED
			: EventRegistrationStatus.WAITLISTED;
		String code = newGuestCode();
		EventRegistration saved = registrationRepository.save(EventRegistration.forGuest(
			eventId, event.getClubId(), request.fullName(), request.email(), request.phone(), code, status, now));

		if (request.email() != null) {
			mailOutbox.enqueue(new OutgoingMail(
				request.email(),
				"Vé tham dự sự kiện: " + event.getName(),
				"Xin chào " + request.fullName() + ",\nMã tham dự của bạn cho sự kiện " + event.getName()
					+ " là: " + code + "\nTrạng thái: " + status.name()));
		}
		return toGuestPass(event, saved, now);
	}

	@Transactional(readOnly = true)
	public GuestPassResponse getPass(String code) {
		EventRegistration reg = registrationRepository.findByGuestCode(code)
			.orElseThrow(() -> new BusinessException(ErrorCode.GUEST_PASS_NOT_FOUND));
		Event event = eventRepository.findById(reg.getEventId())
			.orElseThrow(() -> new BusinessException(ErrorCode.GUEST_PASS_NOT_FOUND));
		return toGuestPass(event, reg, Instant.now(clock));
	}

	@Transactional
	public GuestPassResponse cancelPass(String code) {
		EventRegistration reg = registrationRepository.findByGuestCode(code)
			.orElseThrow(() -> new BusinessException(ErrorCode.GUEST_PASS_NOT_FOUND));
		Event event = eventRepository.findByIdForUpdate(reg.getEventId())
			.orElseThrow(() -> new BusinessException(ErrorCode.GUEST_PASS_NOT_FOUND));
		if (reg.getStatus() == EventRegistrationStatus.CANCELLED) {
			throw new BusinessException(ErrorCode.REGISTRATION_CANCELLED);
		}
		Instant now = Instant.now(clock);
		ClubActivitySettings settings = guard.activitySettingsOf(event.getClubId());
		Instant cancelDeadline = EventService.cancelDeadlineOf(event, reg, settings);
		if (event.effectiveStatus(now).isLocked() || !now.isBefore(cancelDeadline)) {
			throw new BusinessException(ErrorCode.REGISTRATION_LOCKED);
		}
		boolean heldSeat = reg.getStatus().holdsSeat();
		reg.cancel(CancelKind.SELF, now);
		registrationRepository.save(reg);
		if (heldSeat) {
			registrationService.promoteNextWaitlisted(event, now);
		}
		return toGuestPass(event, reg, now);
	}

	private GuestPassResponse toGuestPass(Event event, EventRegistration reg, Instant now) {
		Integer waitlistPos = null;
		if (reg.getStatus() == EventRegistrationStatus.WAITLISTED) {
			List<EventRegistration> waitlist = registrationRepository
				.findByEventIdAndStatusOrderByRegisteredAtAscIdAsc(event.getId(), EventRegistrationStatus.WAITLISTED);
			for (int i = 0; i < waitlist.size(); i++) {
				if (waitlist.get(i).getId().equals(reg.getId())) {
					waitlistPos = i + 1;
					break;
				}
			}
		}
		ClubActivitySettings settings = guard.activitySettingsOf(event.getClubId());
		Instant cancelDeadline = EventService.cancelDeadlineOf(event, reg, settings);
		boolean canCancel = reg.getStatus() != EventRegistrationStatus.CANCELLED
			&& !event.effectiveStatus(now).isLocked()
			&& now.isBefore(cancelDeadline);
		GuestPassResponse.GuestPassEventRef eventRef = new GuestPassResponse.GuestPassEventRef(
			event.getId(), event.getName(), event.getClubName(),
			event.getStartAt(), event.getEndAt(), event.getFormat().name(), event.getLocation());
		return new GuestPassResponse(
			reg.getGuestCode(),
			reg.getGuestFullName(),
			maskEmail(reg.getGuestEmail()),
			maskPhone(reg.getGuestPhone()),
			reg.getStatus().name(),
			waitlistPos,
			reg.getRegisteredAt(),
			reg.getCancelledAt(),
			List.of(),
			eventRef,
			canCancel ? List.of("CANCEL") : List.of());
	}

	private static String newGuestCode() {
		byte[] bytes = new byte[6];
		RANDOM.nextBytes(bytes);
		return "GP-" + HexFormat.of().withUpperCase().formatHex(bytes);
	}

	private static String maskEmail(String email) {
		if (email == null) {
			return null;
		}
		int at = email.indexOf('@');
		if (at <= 1) {
			return "***" + (at >= 0 ? email.substring(at) : "");
		}
		return email.charAt(0) + "***" + email.substring(at);
	}

	private static String maskPhone(String phone) {
		if (phone == null) {
			return null;
		}
		if (phone.length() <= 4) {
			return "****";
		}
		return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 3);
	}

}
