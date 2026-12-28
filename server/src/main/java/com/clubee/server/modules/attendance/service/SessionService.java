package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.attendance.dto.CancelSessionRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionSeriesRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionSeriesResponse;
import com.clubee.server.modules.attendance.dto.RecurrenceInput;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionScopeOptionResponse;
import com.clubee.server.modules.attendance.dto.SessionSummaryResponse;
import com.clubee.server.modules.attendance.dto.UpdateSessionRequest;
import com.clubee.server.modules.attendance.entity.AttendanceSearchText;
import com.clubee.server.modules.attendance.entity.RecurrenceFrequency;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.club.api.NewActivityGate;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionService {

	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final int TITLE_MIN = 3;

	private static final int TITLE_MAX = 150;

	private static final int DESCRIPTION_MAX = 3_000;

	private static final int LOCATION_MAX = 200;

	private static final int CAPACITY_MAX = 99_999;

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final SessionRepository sessionRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final SessionGuard guard;

	private final SessionViewAssembler assembler;

	private final SessionNotices notices;

	private final NewActivityGate activityGate;

	private final Clock clock;

	@Transactional(readOnly = true)
	public List<SessionScopeOptionResponse> scopes(UUID clubId, UUID accountId) {
		SessionViewer viewer = guard.viewerOf(clubId, accountId);
		return activityGate.isOpen(clubId) ? scopesOf(viewer) : List.of();
	}

	private List<SessionScopeOptionResponse> scopesOf(SessionViewer viewer) {
		if (!viewer.standing().working()) {
			return List.of();
		}
		List<SessionScopeOptionResponse> scopes = new ArrayList<>();
		if (viewer.standing().has(Permission.ATT_01)) {
			scopes.add(new SessionScopeOptionResponse(SessionScopeType.CLUB.name(), null, "Toàn CLB"));
		}
		guard.departmentsFor(viewer).forEach(department -> scopes.add(new SessionScopeOptionResponse(
			SessionScopeType.DEPARTMENT.name(), department.id(), "Ban " + department.name())));
		return scopes;
	}

	@Transactional(readOnly = true)
	public PageResponse<SessionSummaryResponse> list(
			UUID clubId,
			UUID accountId,
			String when,
			String scopeTypeRaw,
			UUID departmentId,
			String keyword,
			int page,
			int size) {
		guard.requireRosterMember(clubId, accountId);
		SessionScopeType scopeType = parseScopeType(scopeTypeRaw);
		String normalized = AttendanceSearchText.normalize(keyword);
		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		Instant now = Instant.now(clock);

		Page<Session> result = "PAST".equalsIgnoreCase(when)
			? sessionRepository.searchPast(clubId, scopeType, departmentId, normalized, now, PageRequest.of(safePage, safeSize))
			: sessionRepository.searchUpcoming(clubId, scopeType, departmentId, normalized, now, PageRequest.of(safePage, safeSize));

		Map<UUID, List<Session>> seriesCache = preloadSeries(result.getContent());
		Map<UUID, Integer> actionCounts = assembler.actionCounts(clubId, result.getContent(), accountId);
		Map<UUID, String> departmentNames = guard.departmentNamesOf(clubId);
		return PageResponse.from(result.map(session -> assembler.toSummary(session, seriesCache, departmentNames,
			actionCounts.getOrDefault(session.getId(), 0))));
	}

	@Transactional(readOnly = true)
	public SessionDetailResponse get(UUID clubId, UUID sessionId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		return assembler.toDetail(session, accountId);
	}

	@Transactional
	public SessionDetailResponse create(UUID clubId, UUID accountId, CreateSessionRequest request) {
		UUID departmentId = requireCreationScope(clubId, accountId, request.scopeType(), request.departmentId());

		Map<String, String> errors = validateSessionFields(
			request.title(),
			request.description(),
			request.location(),
			request.startAt(),
			request.endAt(),
			request.capacity(),
			request.registrationDeadline(),
			Instant.now(clock));
		if (!errors.isEmpty()) {
			throw validationException(errors);
		}

		Session saved = sessionRepository.save(Session.create(
			clubId,
			scopeTypeOf(departmentId),
			departmentId,
			null,
			request.title(),
			request.description(),
			request.startAt(),
			request.endAt(),
			request.location(),
			request.capacity(),
			request.registrationDeadline(),
			accountId));
		notices.created(saved, accountId);
		return assembler.toDetail(saved, accountId);
	}

	@Transactional
	public CreateSessionSeriesResponse createSeries(UUID clubId, UUID accountId, CreateSessionSeriesRequest request) {
		UUID departmentId = requireCreationScope(clubId, accountId, request.scopeType(), request.departmentId());

		Instant now = Instant.now(clock);
		Map<String, String> errors = validateSessionFields(
			request.title(),
			request.description(),
			request.location(),
			request.startAt(),
			request.endAt(),
			request.capacity(),
			request.registrationDeadline(),
			now);

		RecurrenceInput recurrence = request.recurrence();
		RecurrenceFrequency frequency = recurrence == null ? null : parseFrequency(recurrence.frequency());
		if (frequency == null) {
			errors.put("recurrence.frequency", "validation.session.recurrence.frequency");
		}
		LocalDate firstDay = request.startAt() == null ? null : request.startAt().atZone(VN_ZONE).toLocalDate();
		if (frequency != null && firstDay != null) {
			String recError = SessionRecurrence.validate(firstDay, frequency, recurrence.until());
			if (recError != null) {
				errors.put("recurrence.until", recError);
			}
		}
		else if (recurrence == null || recurrence.until() == null) {
			errors.put("recurrence.until", "validation.session.recurrence.until");
		}
		if (!errors.isEmpty()) {
			throw validationException(errors);
		}

		List<LocalDate> days = SessionRecurrence.generateDays(firstDay, frequency, recurrence.until());
		UUID seriesId = UUID.randomUUID();
		List<Session> toCreate = new ArrayList<>(days.size());
		for (LocalDate day : days) {
			long dayOffset = ChronoUnit.DAYS.between(firstDay, day);
			Duration shift = Duration.ofDays(dayOffset);
			Instant shiftedStart = request.startAt().plus(shift);
			Instant shiftedEnd = request.endAt().plus(shift);
			Instant shiftedDeadline = request.registrationDeadline() == null
				? null
				: request.registrationDeadline().plus(shift);
			toCreate.add(Session.create(
				clubId,
				scopeTypeOf(departmentId),
				departmentId,
				seriesId,
				request.title(),
				request.description(),
				shiftedStart,
				shiftedEnd,
				request.location(),
				request.capacity(),
				shiftedDeadline,
				accountId));
		}

		List<Session> saved = sessionRepository.saveAll(toCreate);
		notices.seriesCreated(saved, frequency, accountId);
		Map<UUID, List<Session>> seriesCache = new HashMap<>();
		seriesCache.put(seriesId, saved);
		Map<UUID, String> departmentNames = guard.departmentNamesOf(clubId);
		List<SessionSummaryResponse> summaries = saved.stream()
			.map(item -> assembler.toSummary(item, seriesCache, departmentNames, 0))
			.toList();
		return new CreateSessionSeriesResponse(seriesId, summaries);
	}

	@Transactional
	public SessionDetailResponse update(UUID clubId, UUID sessionId, UUID accountId, UpdateSessionRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubIdForUpdate(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.require(Permission.ATT_02, session, accountId);
		SessionGuard.requireVersion(request.version(), session.getVersion(), "error.session.version");
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		Instant now = Instant.now(clock);
		if (!session.getStartAt().isAfter(now)) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.session.started");
		}

		Map<String, String> errors = validateSessionFields(
			request.title(),
			request.description(),
			request.location(),
			request.startAt(),
			request.endAt(),
			request.capacity(),
			request.registrationDeadline(),
			now);
		if (!errors.isEmpty()) {
			throw validationException(errors);
		}

		long taken = registrationRepository.countBySessionIdAndStatus(sessionId, RegistrationStatus.CONFIRMED);
		long waitlisted = registrationRepository.countBySessionIdAndStatus(sessionId, RegistrationStatus.WAITLISTED);
		if (taken + waitlisted > 0) {
			if (request.capacity() == null) {
				throw new BusinessException(ErrorCode.CAPACITY_REQUIRED);
			}
			if (request.capacity() < taken) {
				throw new BusinessException(ErrorCode.CAPACITY_BELOW_TAKEN, taken);
			}
		}

		boolean moved = !session.getStartAt().equals(request.startAt())
			|| !session.getEndAt().equals(request.endAt())
			|| !session.getLocation().equals(request.location());
		session.update(
			request.title(),
			request.description(),
			request.startAt(),
			request.endAt(),
			request.location(),
			request.capacity(),
			request.registrationDeadline());
		session = sessionRepository.save(session);

		if (request.capacity() != null && waitlisted > 0 && request.capacity() > taken) {
			long slots = request.capacity() - taken;
			List<SessionRegistration> queue = registrationRepository
				.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(sessionId, RegistrationStatus.WAITLISTED);
			for (int i = 0; i < queue.size() && i < slots; i++) {
				SessionRegistration next = queue.get(i);
				next.promote(now);
				registrationRepository.save(next);
				notices.promoted(session, next.getAccountId(), accountId);
			}
		}
		if (moved) {
			notices.moved(session, accountId);
		}

		return assembler.toDetail(session, accountId);
	}

	@Transactional
	public SessionDetailResponse cancel(UUID clubId, UUID sessionId, UUID accountId, CancelSessionRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubIdForUpdate(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.require(Permission.ATT_02, session, accountId);
		SessionGuard.requireVersion(request.version(), session.getVersion(), "error.session.version");
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		Instant now = Instant.now(clock);
		if (!session.getStartAt().isAfter(now)) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.session.started");
		}
		if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.session.validation")
				.withFieldError("reason", "validation.session.reason.size");
		}

		session.cancel(accountId, now, request.reason());
		session = sessionRepository.save(session);
		notices.cancelled(session, accountId);
		return assembler.toDetail(session, accountId);
	}

	private UUID requireCreationScope(UUID clubId, UUID accountId, String scopeTypeRaw, UUID requestedDepartmentId) {
		SessionViewer viewer = guard.viewerOf(clubId, accountId);
		if (!viewer.standing().working()) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.session.forbidden.onLeave");
		}
		SessionScopeType scopeType = parseScopeType(scopeTypeRaw);
		UUID departmentId = scopeType == SessionScopeType.DEPARTMENT ? requestedDepartmentId : null;
		boolean allowed = scopeType != null && scopesOf(viewer).stream()
			.anyMatch(scope -> scope.type().equals(scopeType.name()) && Objects.equals(scope.departmentId(), departmentId));
		if (!allowed) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(scopeType == SessionScopeType.CLUB
				? "error.session.forbidden.createClub" : "error.session.forbidden.createDepartment");
		}
		activityGate.requireOpen(clubId);
		return departmentId;
	}

	private static SessionScopeType scopeTypeOf(UUID departmentId) {
		return departmentId == null ? SessionScopeType.CLUB : SessionScopeType.DEPARTMENT;
	}

	private Map<UUID, List<Session>> preloadSeries(List<Session> sessions) {
		Set<UUID> seriesIds = new HashSet<>();
		for (Session session : sessions) {
			if (session.getSeriesId() != null) {
				seriesIds.add(session.getSeriesId());
			}
		}
		Map<UUID, List<Session>> map = new HashMap<>();
		if (!seriesIds.isEmpty()) {
			for (Session item : sessionRepository.findBySeriesIdInOrderByStartAtAscIdAsc(seriesIds)) {
				map.computeIfAbsent(item.getSeriesId(), ignored -> new ArrayList<>()).add(item);
			}
		}
		return map;
	}

	private static Map<String, String> validateSessionFields(
			String title,
			String description,
			String location,
			Instant startAt,
			Instant endAt,
			Integer capacity,
			Instant registrationDeadline,
			Instant now) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (title.length() < TITLE_MIN || title.length() > TITLE_MAX) {
			errors.put("title", "validation.session.title.size");
		}
		if (description.length() > DESCRIPTION_MAX) {
			errors.put("description", "validation.session.description.size");
		}
		if (location.isEmpty() || location.length() > LOCATION_MAX) {
			errors.put("location", "validation.session.location.size");
		}
		if (startAt == null || !startAt.isAfter(now)) {
			errors.put("startAt", "validation.session.startAt.future");
		}
		if (endAt == null || (startAt != null && !endAt.isAfter(startAt))) {
			errors.put("endAt", "validation.session.endAt.afterStart");
		}
		if (capacity != null && (capacity < 1 || capacity > CAPACITY_MAX)) {
			errors.put("capacity", "validation.session.capacity.range");
		}
		if (registrationDeadline != null && startAt != null && registrationDeadline.isAfter(startAt)) {
			errors.put("registrationDeadline", "validation.session.registrationDeadline.beforeStart");
		}
		return errors;
	}

	private static SessionScopeType parseScopeType(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return SessionScopeType.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static RecurrenceFrequency parseFrequency(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return RecurrenceFrequency.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static BusinessException validationException(Map<String, String> fieldErrors) {
		BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.session.validation");
		fieldErrors.forEach(ex::withFieldError);
		return ex;
	}

}
