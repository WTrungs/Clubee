package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionRegistrationRowResponse;
import com.clubee.server.modules.attendance.entity.AttendanceSearchText;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionRegistrationService {

	private final SessionRepository sessionRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final SessionGuard guard;

	private final SessionViewAssembler assembler;

	private final SessionNotices notices;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<SessionRegistrationRowResponse> list(
			UUID clubId, UUID sessionId, UUID accountId, String keyword, int page, int size) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.requireManager(session, accountId);

		List<SessionRegistration> active = registrationRepository.findAllActiveBySessionId(sessionId);
		Set<UUID> accountIds = new HashSet<>();
		for (SessionRegistration reg : active) {
			accountIds.add(reg.getAccountId());
		}
		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(accountIds);

		String normalized = AttendanceSearchText.normalize(keyword);
		List<SessionRegistrationRowResponse> rows = new ArrayList<>();
		int waitPos = 0;
		for (SessionRegistration reg : active) {
			Integer position = null;
			if (reg.getStatus() == RegistrationStatus.WAITLISTED) {
				waitPos++;
				position = waitPos;
			}
			AttendancePersonRef attendee = people.getOrDefault(
				reg.getAccountId(), new AttendancePersonRef(reg.getAccountId(), ""));
			if (!normalized.isEmpty() && !AttendanceSearchText.normalize(attendee.fullName()).contains(normalized)) {
				continue;
			}
			rows.add(new SessionRegistrationRowResponse(
				reg.getId(),
				attendee,
				reg.getStatus().name(),
				position,
				reg.getRegisteredAt(),
				reg.getPromotedAt()));
		}

		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 200);
		int totalElements = rows.size();
		int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
		int from = Math.min(safePage * safeSize, totalElements);
		int to = Math.min(from + safeSize, totalElements);
		return new PageResponse<>(rows.subList(from, to), safePage, safeSize, totalElements, totalPages);
	}

	@Transactional
	public SessionDetailResponse register(UUID clubId, UUID sessionId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubIdForUpdate(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		if (!guard.viewerOf(clubId, accountId).belongsTo(session)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.session.forbidden.register");
		}
		if (registrationRepository.findActive(sessionId, accountId).isPresent()) {
			throw new BusinessException(ErrorCode.ALREADY_REGISTERED);
		}
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		if (session.getCapacity() == null) {
			throw new BusinessException(ErrorCode.REGISTRATION_NOT_REQUIRED);
		}
		Instant now = Instant.now(clock);
		if (!now.isBefore(session.effectiveRegistrationDeadline())) {
			throw new BusinessException(ErrorCode.REGISTRATION_CLOSED);
		}

		long taken = registrationRepository.countBySessionIdAndStatus(sessionId, RegistrationStatus.CONFIRMED);
		RegistrationStatus status = taken < session.getCapacity()
			? RegistrationStatus.CONFIRMED
			: RegistrationStatus.WAITLISTED;
		registrationRepository.save(SessionRegistration.create(sessionId, clubId, accountId, status, now));
		return assembler.toDetail(session, accountId);
	}

	@Transactional
	public SessionDetailResponse cancel(UUID clubId, UUID sessionId, UUID registrationId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubIdForUpdate(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		SessionRegistration reg = registrationRepository.findByIdAndSessionIdAndClubId(registrationId, sessionId, clubId)
			.filter(candidate -> candidate.getAccountId().equals(accountId))
			.orElseThrow(() -> new BusinessException(ErrorCode.REGISTRATION_NOT_FOUND));
		if (reg.getStatus() == RegistrationStatus.CANCELLED) {
			throw new BusinessException(ErrorCode.REGISTRATION_CANCELLED);
		}
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		Instant now = Instant.now(clock);
		int cancelHours = guard.attendanceSettingsOf(clubId).registrationCancelHours();
		Instant cancelDeadline = SessionViewAssembler.cancelDeadlineOf(session, reg.getStatus(), cancelHours);
		if (!now.isBefore(cancelDeadline)) {
			throw new BusinessException(ErrorCode.CANCEL_DEADLINE_PASSED)
				.withDetail("error.session.cancelPastDeadline", DateText.dateTime(cancelDeadline));
		}

		boolean wasConfirmed = reg.getStatus() == RegistrationStatus.CONFIRMED;
		reg.cancel(now);
		registrationRepository.save(reg);

		if (wasConfirmed && session.getCapacity() != null) {
			long confirmedCount = registrationRepository.countBySessionIdAndStatus(sessionId, RegistrationStatus.CONFIRMED);
			if (confirmedCount < session.getCapacity()) {
				List<SessionRegistration> waitlist = registrationRepository
					.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(sessionId, RegistrationStatus.WAITLISTED);
				if (!waitlist.isEmpty()) {
					SessionRegistration next = waitlist.getFirst();
					next.promote(now);
					registrationRepository.save(next);
					notices.promoted(session, next.getAccountId(), accountId);
				}
			}
		}

		return assembler.toDetail(session, accountId);
	}

}
