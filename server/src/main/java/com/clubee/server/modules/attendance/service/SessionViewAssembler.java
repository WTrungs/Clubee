package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.dto.AbsenceDecisionResponse;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.MyAbsenceRequestResponse;
import com.clubee.server.modules.attendance.dto.MySessionRegistrationResponse;
import com.clubee.server.modules.attendance.dto.SessionCancellationResponse;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionScopeResponse;
import com.clubee.server.modules.attendance.dto.SessionSeatsResponse;
import com.clubee.server.modules.attendance.dto.SessionSeriesInfoResponse;
import com.clubee.server.modules.attendance.dto.SessionSummaryResponse;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.PendingAbsences;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SessionViewAssembler {

	private final SessionRepository sessionRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final AbsenceRequestRepository absenceRepository;

	private final SessionGuard guard;

	private final Clock clock;

	Map<UUID, Integer> actionCounts(UUID clubId, List<Session> sessions, UUID viewerId) {
		SessionViewer viewer = guard.viewerOf(clubId, viewerId);
		List<UUID> reviewed = sessions.stream()
			.filter(session -> !session.isCancelled() && !session.isAttendanceClosed())
			.filter(session -> viewer.can(Permission.ATT_03, session))
			.map(Session::getId)
			.toList();
		return reviewed.isEmpty() ? Map.of() : absenceRepository.countPendingBySession(reviewed).stream()
			.collect(Collectors.toMap(PendingAbsences::sessionId, count -> Math.toIntExact(count.total())));
	}

	SessionSummaryResponse toSummary(Session session, Map<UUID, List<Session>> seriesCache,
		Map<UUID, String> departmentNames, int actionCount) {
		SessionSeriesInfoResponse seriesInfo = null;
		if (session.getSeriesId() != null) {
			List<Session> items = seriesCache.computeIfAbsent(
				session.getSeriesId(), sessionRepository::findBySeriesIdOrderByStartAtAscIdAsc);
			int index = 1;
			for (int i = 0; i < items.size(); i++) {
				if (items.get(i).getId().equals(session.getId())) {
					index = i + 1;
					break;
				}
			}
			seriesInfo = new SessionSeriesInfoResponse(session.getSeriesId(), index, items.size());
		}
		return new SessionSummaryResponse(
			session.getId(),
			session.getClubId(),
			session.getTitle(),
			new SessionScopeResponse(session.getScopeType().name(), session.getDepartmentId(),
				session.getDepartmentId() == null ? null : departmentNames.get(session.getDepartmentId())),
			session.getStartAt(),
			session.getEndAt(),
			session.getLocation(),
			session.getCapacity(),
			session.getRegistrationDeadline(),
			session.isAttendanceClosed(),
			seriesInfo,
			session.isCancelled(),
			actionCount);
	}

	SessionDetailResponse toDetail(Session session, UUID viewerId) {
		Instant now = Instant.now(clock);
		SessionViewer viewer = guard.viewerOf(session.getClubId(), viewerId);
		boolean manages = viewer.manages(session);
		Integer pendingAbsenceCount = manages
			? (int) absenceRepository.countBySessionIdAndStatus(session.getId(), AbsenceRequestStatus.PENDING)
			: null;
		boolean reviewable = viewer.can(Permission.ATT_03, session) && !session.isCancelled()
			&& !session.isAttendanceClosed();
		SessionSummaryResponse summary = toSummary(session, new java.util.HashMap<>(),
			guard.departmentNamesOf(session.getClubId()), reviewable ? pendingAbsenceCount : 0);
		boolean inAudience = viewer.belongsTo(session);

		Optional<SessionRegistration> myRegOpt = registrationRepository.findActive(session.getId(), viewerId);
		List<AbsenceRequest> myAbsences = absenceRepository.findNonWithdrawnByAccount(session.getId(), viewerId);
		AbsenceRequest latestAbsence = myAbsences.isEmpty() ? null : myAbsences.getFirst();
		boolean hasActiveAbsence = latestAbsence != null
			&& (latestAbsence.getStatus() == AbsenceRequestStatus.PENDING
				|| latestAbsence.getStatus() == AbsenceRequestStatus.APPROVED);

		Set<UUID> peopleIds = new HashSet<>();
		peopleIds.add(session.getCreatedBy());
		if (session.getCancelledBy() != null) {
			peopleIds.add(session.getCancelledBy());
		}
		if (latestAbsence != null && latestAbsence.getDecidedBy() != null) {
			peopleIds.add(latestAbsence.getDecidedBy());
		}
		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(peopleIds);

		SessionSeatsResponse seats = null;
		if (session.getCapacity() != null) {
			int taken = (int) registrationRepository.countBySessionIdAndStatus(session.getId(), RegistrationStatus.CONFIRMED);
			int waitlist = (int) registrationRepository.countBySessionIdAndStatus(session.getId(), RegistrationStatus.WAITLISTED);
			seats = new SessionSeatsResponse(session.getCapacity(), taken, waitlist);
		}

		MySessionRegistrationResponse myRegistration = myRegOpt
			.map(reg -> toMyRegistration(session, reg, now))
			.orElse(null);

		MyAbsenceRequestResponse myAbsence = latestAbsence == null
			? null
			: toMyAbsence(session, latestAbsence, people, now);

		List<String> allowedActions = new ArrayList<>();
		if (!session.isCancelled()) {
			if (manages) {
				allowedActions.add("VIEW_ATTENDANCE");
				if (session.getCapacity() != null) {
					allowedActions.add("VIEW_REGISTRATIONS");
				}
				allowedActions.add("VIEW_ABSENCE_REQUESTS");
				if (session.getStartAt().isAfter(now) && viewer.can(Permission.ATT_02, session)) {
					allowedActions.add("EDIT");
					allowedActions.add("CANCEL");
				}
			}
			boolean registrationOpen = session.getCapacity() != null
				&& now.isBefore(session.effectiveRegistrationDeadline());
			if (registrationOpen && inAudience && myRegOpt.isEmpty()) {
				allowedActions.add("REGISTER");
			}
			boolean eligibleForAbsence = session.getCapacity() == null
				? inAudience
				: myRegOpt.map(reg -> reg.getStatus() == RegistrationStatus.CONFIRMED).orElse(false);
			if (session.getStartAt().isAfter(now)
					&& !session.isAttendanceClosed()
					&& eligibleForAbsence
					&& !hasActiveAbsence) {
				allowedActions.add("REQUEST_ABSENCE");
			}
		}

		SessionCancellationResponse cancellation = session.isCancelled() && session.getCancelledBy() != null
			? new SessionCancellationResponse(
				people.getOrDefault(session.getCancelledBy(), new AttendancePersonRef(session.getCancelledBy(), "")),
				session.getCancelledAt(),
				session.getCancelReason())
			: null;

		return new SessionDetailResponse(
			summary.id(),
			summary.clubId(),
			summary.title(),
			summary.scope(),
			summary.startAt(),
			summary.endAt(),
			summary.location(),
			summary.capacity(),
			summary.registrationDeadline(),
			summary.attendanceClosed(),
			summary.series(),
			summary.cancelled(),
			summary.actionCount(),
			session.getDescription(),
			people.getOrDefault(session.getCreatedBy(), new AttendancePersonRef(session.getCreatedBy(), "")),
			session.getCreatedAt(),
			List.copyOf(allowedActions),
			cancellation,
			seats,
			myRegistration,
			myAbsence,
			pendingAbsenceCount,
			session.getVersion());
	}

	MySessionRegistrationResponse toMyRegistration(Session session, SessionRegistration reg, Instant now) {
		int cancelHours = guard.attendanceSettingsOf(session.getClubId()).registrationCancelHours();
		Instant cancelDeadline = cancelDeadlineOf(session, reg.getStatus(), cancelHours);
		Integer waitlistPosition = null;
		if (reg.getStatus() == RegistrationStatus.WAITLISTED) {
			List<SessionRegistration> waitlist = registrationRepository
				.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(session.getId(), RegistrationStatus.WAITLISTED);
			for (int i = 0; i < waitlist.size(); i++) {
				if (waitlist.get(i).getId().equals(reg.getId())) {
					waitlistPosition = i + 1;
					break;
				}
			}
		}
		List<String> actions = (!session.isCancelled() && now.isBefore(cancelDeadline))
			? List.of("CANCEL")
			: List.of();
		return new MySessionRegistrationResponse(
			reg.getId(),
			reg.getStatus().name(),
			waitlistPosition,
			reg.getRegisteredAt(),
			reg.getPromotedAt(),
			cancelDeadline,
			actions);
	}

	static Instant cancelDeadlineOf(Session session, RegistrationStatus status, int cancelHours) {
		if (status == RegistrationStatus.WAITLISTED) {
			return session.getStartAt();
		}
		return session.getStartAt().minus(Duration.ofHours(cancelHours));
	}

	private static MyAbsenceRequestResponse toMyAbsence(
			Session session,
			AbsenceRequest req,
			Map<UUID, AttendancePersonRef> people,
			Instant now) {
		AbsenceDecisionResponse decision = req.getDecidedBy() == null
			? null
			: new AbsenceDecisionResponse(
				people.getOrDefault(req.getDecidedBy(), new AttendancePersonRef(req.getDecidedBy(), "")),
				req.getDecidedAt(),
				req.getDecisionNote());
		boolean canWithdraw = !session.isCancelled()
			&& session.getStartAt().isAfter(now)
			&& (req.getStatus() == AbsenceRequestStatus.PENDING || req.getStatus() == AbsenceRequestStatus.APPROVED);
		return new MyAbsenceRequestResponse(
			req.getId(),
			req.getStatus().name(),
			req.getReason(),
			req.getCreatedAt(),
			decision,
			canWithdraw ? List.of("WITHDRAW") : List.of(),
			req.getVersion());
	}

}
