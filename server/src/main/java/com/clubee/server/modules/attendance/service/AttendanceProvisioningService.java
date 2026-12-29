package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.api.AttendanceProvisioning;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.EventAttendanceDay;
import com.clubee.server.modules.attendance.entity.EventAttendanceRecord;
import com.clubee.server.modules.attendance.entity.EventGuestCheckIn;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceChange;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.EventAttendanceDayRepository;
import com.clubee.server.modules.attendance.repository.EventAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.EventGuestCheckInRepository;
import com.clubee.server.modules.attendance.repository.SessionAttendanceChangeRepository;
import com.clubee.server.modules.attendance.repository.SessionAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AttendanceProvisioningService implements AttendanceProvisioning {

	private final SessionRepository sessionRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final AbsenceRequestRepository absenceRepository;

	private final SessionAttendanceRecordRepository recordRepository;

	private final SessionAttendanceChangeRepository changeRepository;

	private final EventAttendanceDayRepository eventDayRepository;

	private final EventAttendanceRecordRepository eventRecordRepository;

	private final EventGuestCheckInRepository guestCheckInRepository;

	@Override
	@Transactional
	public UUID createSessionIfMissing(SeedSession spec) {
		Optional<Session> existing = sessionRepository.findOverlappingInClubs(
			List.of(spec.clubId()),
			Instant.parse("2020-01-01T00:00:00Z"),
			Instant.parse("2035-01-01T00:00:00Z")).stream()
			.filter(s -> s.getTitle().equalsIgnoreCase(spec.title()))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Session session = Session.create(
			spec.clubId(),
			SessionScopeType.valueOf(spec.scopeType()),
			spec.departmentId(),
			null,
			spec.title(),
			spec.description(),
			spec.startAt(),
			spec.endAt(),
			spec.location(),
			spec.capacity(),
			spec.registrationDeadline(),
			spec.createdBy());
		if (spec.closedBy() != null && spec.closedAt() != null) {
			session.closeAttendance(spec.closedBy(), spec.closedAt());
		}
		return sessionRepository.save(session).getId();
	}

	@Override
	@Transactional
	public void addSessionRegistrationIfMissing(UUID sessionId, UUID clubId, UUID accountId, String status,
		Instant registeredAt, Instant cancelledAt) {
		RegistrationStatus target = RegistrationStatus.valueOf(status);
		if (target != RegistrationStatus.CANCELLED) {
			if (registrationRepository.findActive(sessionId, accountId).isPresent()) {
				return;
			}
		}
		else {
			boolean exists = registrationRepository
				.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(sessionId, RegistrationStatus.CANCELLED).stream()
				.anyMatch(r -> r.getAccountId().equals(accountId));
			if (exists) {
				return;
			}
		}
		RegistrationStatus initial = target == RegistrationStatus.CANCELLED ? RegistrationStatus.CONFIRMED : target;
		SessionRegistration reg = SessionRegistration.create(sessionId, clubId, accountId, initial, registeredAt);
		if (target == RegistrationStatus.CANCELLED) {
			reg.cancel(cancelledAt);
		}
		registrationRepository.save(reg);
	}

	@Override
	@Transactional
	public void addAbsenceRequestIfMissing(UUID sessionId, UUID clubId, UUID accountId, String reason, String status,
		UUID decidedBy, Instant decidedAt, String decisionNote) {
		boolean exists = absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(sessionId).stream()
			.anyMatch(req -> req.getAccountId().equals(accountId));
		if (exists) {
			return;
		}
		AbsenceRequest request = AbsenceRequest.submit(sessionId, clubId, accountId, reason);
		AbsenceRequestStatus target = AbsenceRequestStatus.valueOf(status);
		switch (target) {
			case APPROVED -> request.approve(decidedBy, decidedAt, decisionNote);
			case REJECTED -> request.reject(decidedBy, decidedAt, decisionNote);
			case WITHDRAWN -> request.withdraw();
			case PENDING -> {
			}
		}
		absenceRepository.save(request);
	}

	@Override
	@Transactional
	public UUID addSessionAttendanceIfMissing(UUID sessionId, UUID clubId, UUID accountId, String status, String method,
		Instant recordedAt, UUID recordedBy, boolean extra) {
		Optional<SessionAttendanceRecord> existing = recordRepository.findBySessionIdAndAccountId(sessionId, accountId);
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		SessionAttendanceRecord record = SessionAttendanceRecord.record(sessionId, clubId, accountId,
			AttendanceStatus.valueOf(status), AttendanceMethod.valueOf(method), recordedAt, recordedBy, extra);
		return recordRepository.saveAndFlush(record).getId();
	}

	@Override
	@Transactional
	public void addSessionAttendanceChangeIfMissing(UUID recordId, UUID changedBy, Instant changedAt, String fromStatus,
		String toStatus, String reason) {
		if (!changeRepository.findByRecordIdInOrderByChangedAtAscIdAsc(List.of(recordId)).isEmpty()) {
			return;
		}
		changeRepository.save(SessionAttendanceChange.of(
			recordId,
			changedBy,
			changedAt,
			fromStatus == null ? null : AttendanceStatus.valueOf(fromStatus),
			AttendanceStatus.valueOf(toStatus),
			reason));
	}

	@Override
	@Transactional
	public void ensureEventAttendanceDay(UUID eventId, UUID clubId, LocalDate dayDate, UUID closedBy, Instant closedAt) {
		Optional<EventAttendanceDay> existing = eventDayRepository.findByEventIdAndDayDate(eventId, dayDate);
		if (existing.isPresent()) {
			return;
		}
		EventAttendanceDay day = EventAttendanceDay.open(eventId, clubId, dayDate);
		if (closedBy != null && closedAt != null) {
			day.close(closedBy, closedAt);
		}
		eventDayRepository.saveAndFlush(day);
	}

	@Override
	@Transactional
	public void addEventAttendanceRecordIfMissing(UUID eventId, UUID clubId, LocalDate dayDate, UUID accountId,
		String status, String method, boolean extra, UUID recordedBy, Instant recordedAt) {
		if (eventRecordRepository.findByEventIdAndDayDateAndAccountId(eventId, dayDate, accountId).isPresent()) {
			return;
		}
		eventRecordRepository.saveAndFlush(EventAttendanceRecord.record(
			eventId, clubId, dayDate, accountId, AttendanceStatus.valueOf(status), AttendanceMethod.valueOf(method),
			extra, recordedBy, recordedAt));
	}

	@Override
	@Transactional
	public void addEventGuestCheckInIfMissing(UUID eventId, UUID clubId, LocalDate dayDate, UUID registrationId,
		UUID checkedInBy, Instant checkedInAt) {
		if (guestCheckInRepository.findByEventIdAndDayDateAndRegistrationId(eventId, dayDate, registrationId)
			.isPresent()) {
			return;
		}
		guestCheckInRepository.save(EventGuestCheckIn.of(eventId, clubId, dayDate, registrationId, checkedInBy,
			checkedInAt));
	}

}
