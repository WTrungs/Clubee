package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.attendance.dto.AbsenceDecisionRequest;
import com.clubee.server.modules.attendance.dto.AbsenceDecisionResponse;
import com.clubee.server.modules.attendance.dto.AbsenceRequestRowResponse;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.CreateAbsenceRequestDto;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.WithdrawAbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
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
public class AbsenceRequestService {

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final SessionRepository sessionRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final AbsenceRequestRepository absenceRepository;

	private final SessionGuard guard;

	private final SessionViewAssembler assembler;

	private final SessionNotices notices;

	private final Clock clock;

	@Transactional(readOnly = true)
	public List<AbsenceRequestRowResponse> list(UUID clubId, UUID sessionId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		boolean decides = guard.requireManager(session, accountId).can(Permission.ATT_03, session);

		List<AbsenceRequest> requests = absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(sessionId).stream()
			.sorted(Comparator
				.comparingInt((AbsenceRequest req) -> statusRank(req.getStatus()))
				.thenComparing(AbsenceRequest::getCreatedAt)
				.thenComparing(AbsenceRequest::getId))
			.toList();
		Set<UUID> peopleIds = new HashSet<>();
		for (AbsenceRequest req : requests) {
			peopleIds.add(req.getAccountId());
			if (req.getDecidedBy() != null) {
				peopleIds.add(req.getDecidedBy());
			}
		}
		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(peopleIds);
		return requests.stream()
			.map(req -> toRow(session, req, people, decides))
			.toList();
	}

	@Transactional
	public SessionDetailResponse submit(UUID clubId, UUID sessionId, UUID accountId, CreateAbsenceRequestDto request) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		if (session.isAttendanceClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		Instant now = Instant.now(clock);
		if (!session.getStartAt().isAfter(now)) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.session.started");
		}
		boolean eligible = session.getCapacity() == null
			? guard.viewerOf(clubId, accountId).belongsTo(session)
			: registrationRepository.findActive(sessionId, accountId)
				.map(reg -> reg.getStatus() == RegistrationStatus.CONFIRMED)
				.orElse(false);
		if (!eligible) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.session.forbidden.absence");
		}
		if (absenceRepository.findActive(sessionId, accountId).isPresent()) {
			throw new BusinessException(ErrorCode.ABSENCE_ALREADY_EXISTS);
		}
		if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.session.validation")
				.withFieldError("reason", "validation.session.reason.size");
		}

		notices.absenceRequested(session,
			absenceRepository.save(AbsenceRequest.submit(sessionId, clubId, accountId, request.reason())));
		return assembler.toDetail(session, accountId);
	}

	@Transactional
	public SessionDetailResponse withdraw(
			UUID clubId, UUID sessionId, UUID requestId, UUID accountId, WithdrawAbsenceRequest body) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		AbsenceRequest req = absenceRepository.findByIdAndSessionIdAndClubId(requestId, sessionId, clubId)
			.filter(candidate -> candidate.getAccountId().equals(accountId))
			.orElseThrow(() -> new BusinessException(ErrorCode.ABSENCE_NOT_FOUND));

		SessionGuard.requireVersion(body == null ? null : body.version(), req.getVersion(), "error.session.absence.version");
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		Instant now = Instant.now(clock);
		if (!session.getStartAt().isAfter(now)) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.session.started");
		}
		if (req.getStatus() != AbsenceRequestStatus.PENDING && req.getStatus() != AbsenceRequestStatus.APPROVED) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.session.absence.cannotWithdraw");
		}

		req.withdraw();
		absenceRepository.save(req);
		return assembler.toDetail(session, accountId);
	}

	@Transactional
	public AbsenceRequestRowResponse decide(
			UUID clubId, UUID sessionId, UUID requestId, UUID accountId, AbsenceDecisionRequest body) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.require(Permission.ATT_03, session, accountId);
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		if (session.isAttendanceClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		AbsenceRequest req = absenceRepository.findByIdAndSessionIdAndClubId(requestId, sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ABSENCE_NOT_FOUND));

		SessionGuard.requireVersion(body.version(), req.getVersion(), "error.session.absence.version");
		if (req.getStatus() != AbsenceRequestStatus.PENDING) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.session.absence.notPending");
		}

		boolean approve = "APPROVE".equals(body.decision());
		boolean reject = "REJECT".equals(body.decision());
		if (!approve && !reject) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.session.validation")
				.withFieldError("decision", "validation.session.decision.invalid");
		}
		if (reject && (body.note().length() < REASON_MIN || body.note().length() > REASON_MAX)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.session.validation")
				.withFieldError("note", "validation.session.decisionNote.required");
		}
		if (approve && body.note().length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.session.validation")
				.withFieldError("note", "validation.session.decisionNote.size");
		}

		Instant now = Instant.now(clock);
		String note = body.note().isEmpty() ? null : body.note();
		if (approve) {
			req.approve(accountId, now, note);
		}
		else {
			req.reject(accountId, now, note);
		}
		req = absenceRepository.save(req);
		notices.absenceDecided(session, req);

		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(Set.of(req.getAccountId(), accountId));
		return toRow(session, req, people, true);
	}

	private static AbsenceRequestRowResponse toRow(
			Session session,
			AbsenceRequest req,
			Map<UUID, AttendancePersonRef> people,
			boolean decides) {
		AbsenceDecisionResponse decision = req.getDecidedBy() == null
			? null
			: new AbsenceDecisionResponse(
				people.getOrDefault(req.getDecidedBy(), new AttendancePersonRef(req.getDecidedBy(), "")),
				req.getDecidedAt(),
				req.getDecisionNote());
		boolean canDecide = decides
			&& !session.isCancelled()
			&& !session.isAttendanceClosed()
			&& req.getStatus() == AbsenceRequestStatus.PENDING;
		return new AbsenceRequestRowResponse(
			req.getId(),
			people.getOrDefault(req.getAccountId(), new AttendancePersonRef(req.getAccountId(), "")),
			req.getStatus().name(),
			req.getReason(),
			req.getCreatedAt(),
			decision,
			canDecide ? List.of("DECIDE") : List.of(),
			req.getVersion(),
			canDecide);
	}

	private static int statusRank(AbsenceRequestStatus status) {
		return switch (status) {
			case PENDING -> 0;
			case APPROVED -> 1;
			case REJECTED -> 2;
			case WITHDRAWN -> 3;
		};
	}

}
