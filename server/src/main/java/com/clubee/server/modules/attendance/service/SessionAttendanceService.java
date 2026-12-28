package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.attendance.dto.AttendanceAbsenceNoteResponse;
import com.clubee.server.modules.attendance.dto.AttendanceActivityRefResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCandidateResponse;
import com.clubee.server.modules.attendance.dto.AttendanceChangeResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCountsResponse;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.AttendanceRecordDetailResponse;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.dto.CloseAttendanceRequest;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceSearchText;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceChange;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.SessionAttendanceChangeRepository;
import com.clubee.server.modules.attendance.repository.SessionAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.org.api.Permission;
import java.text.Collator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionAttendanceService {

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private static final Set<String> ALLOWED_FILTERS = Set.of(
		"PRESENT", "LATE", "EXCUSED", "ABSENT", "UNMARKED", "EXTRA");

	private final SessionRepository sessionRepository;

	private final SessionAttendanceRecordRepository recordRepository;

	private final SessionAttendanceChangeRepository changeRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final AbsenceRequestRepository absenceRepository;

	private final SessionGuard guard;

	private final AttendancePoints points;

	private final AttendanceEdits edits;

	private final Clock clock;

	@Transactional(readOnly = true)
	public AttendanceSheetResponse getSheet(
			UUID clubId, UUID sessionId, UUID viewerId, String q, String statusFilter, int page, int size) {
		Session session = requireSheetSession(clubId, sessionId, viewerId);
		String normalizedFilter = statusFilter == null || statusFilter.isBlank() ? null : statusFilter.strip();
		if (normalizedFilter != null && !ALLOWED_FILTERS.contains(normalizedFilter)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.filter")
				.withFieldError("status", "validation.attendance.status.invalid");
		}
		return buildSheet(
			session, viewerId, q, normalizedFilter, page, Math.clamp(size, 1, 200), Instant.now(clock));
	}

	Session requireSheetSession(UUID clubId, UUID sessionId, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.requireManager(session, viewerId);
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		return session;
	}

	AttendanceSheetResponse fullSheet(Session session, UUID viewerId) {
		return buildSheet(session, viewerId, null, null, 0, Integer.MAX_VALUE, Instant.now(clock));
	}

	@Transactional(readOnly = true)
	public List<AttendanceCandidateResponse> listCandidates(UUID clubId, UUID sessionId, UUID actorId, String q) {
		Session session = requireSheetSession(clubId, sessionId, actorId);
		Set<UUID> excluded = new HashSet<>();
		if (!session.isAttendanceClosed()) {
			List<SessionRegistration> confirmed = registrationRepository
				.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(sessionId, RegistrationStatus.CONFIRMED);
			excluded.addAll(guard.expectedAccountIds(session, confirmed));
		}
		for (SessionAttendanceRecord rec : recordRepository.findBySessionId(sessionId)) {
			excluded.add(rec.getAccountId());
		}
		List<UUID> candidateIds = guard.rosterMemberIds(clubId).stream()
			.filter(id -> !excluded.contains(id))
			.toList();
		Map<UUID, AttendancePersonRef> names = guard.personRefsOf(candidateIds);
		Map<UUID, String> departmentNames = guard.departmentNamesOf(clubId, candidateIds);
		String keyword = q == null ? "" : AttendanceSearchText.normalize(q);
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		return candidateIds.stream()
			.map(id -> names.getOrDefault(id, new AttendancePersonRef(id, "")))
			.filter(p -> keyword.isEmpty() || AttendanceSearchText.normalize(p.fullName()).contains(keyword))
			.sorted(Comparator.comparing(AttendancePersonRef::fullName, collator))
			.limit(20)
			.map(p -> new AttendanceCandidateResponse(p.id(), p.fullName(), departmentNames.get(p.id())))
			.toList();
	}

	@Transactional
	public AttendanceRowResponse markOrEdit(
			UUID clubId, UUID sessionId, UUID targetUserId, UUID actorId, MarkAttendanceRequest request) {
		guard.requireRosterMember(clubId, actorId);
		Session session = sessionRepository.findByIdAndClubIdForUpdate(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.requireManager(session, actorId);
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}

		AttendanceStatus newStatus = parseStatus(request == null ? null : request.status());
		if (newStatus == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.status")
				.withFieldError("status", "validation.attendance.status.invalid");
		}

		List<UUID> expectedIds = expectedAccountIdsOf(session);
		Set<UUID> expectedSet = new HashSet<>(expectedIds);
		SessionAttendanceRecord existing = recordRepository.findBySessionIdAndAccountId(sessionId, targetUserId)
			.orElse(null);
		if (existing == null && !expectedSet.contains(targetUserId) && !guard.isRosterMember(clubId, targetUserId)) {
			throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
		}

		Instant now = Instant.now(clock);
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);

		if (session.isAttendanceClosed()) {
			return editClosed(session, targetUserId, actorId, request, newStatus, existing, expectedSet, settings, now);
		}

		guard.require(Permission.ATT_05, session, actorId);
		Instant opensAt = opensAtOf(session, settings);
		if (now.isBefore(opensAt)) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}
		long currentVersion = recordVersionOf(existing);
		if (!Objects.equals(request.version(), currentVersion)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.attendance.version.record");
		}

		SessionAttendanceRecord saved;
		if (existing != null) {
			existing.updateStatus(newStatus, AttendanceMethod.MANUAL, now, actorId);
			saved = recordRepository.saveAndFlush(existing);
		}
		else {
			boolean extra = !expectedSet.contains(targetUserId);
			saved = recordRepository.saveAndFlush(SessionAttendanceRecord.record(
				sessionId, clubId, targetUserId, newStatus, AttendanceMethod.MANUAL, now, actorId, extra));
		}
		session.bumpAttendanceSheetVersion();
		sessionRepository.save(session);
		return buildSingleRow(session, targetUserId, saved);
	}

	@Transactional
	public AttendanceSheetResponse closeAttendance(
			UUID clubId, UUID sessionId, UUID actorId, CloseAttendanceRequest request) {
		guard.requireRosterMember(clubId, actorId);
		Session session = sessionRepository.findByIdAndClubIdForUpdate(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.require(Permission.ATT_06, session, actorId);
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		if (request == null || !"CLOSE".equals(request.action())) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.attendance.validation.action");
		}

		Instant now = Instant.now(clock);
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);
		if (now.isBefore(opensAtOf(session, settings))) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}
		if (session.isAttendanceClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		if (!Objects.equals(request.version(), session.getAttendanceSheetVersion())) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.attendance.version.sheet");
		}

		List<UUID> expectedIds = expectedAccountIdsOf(session);
		Map<UUID, AttendanceStatus> marks = new HashMap<>();
		for (SessionAttendanceRecord existing : recordRepository.findBySessionId(sessionId)) {
			marks.put(existing.getAccountId(), existing.getStatus());
		}
		Set<UUID> excusedIds = approvedAbsenteesOf(
			absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(sessionId));

		for (UUID expectedId : expectedIds) {
			if (!marks.containsKey(expectedId)) {
				AttendanceStatus status = excusedIds.contains(expectedId)
					? AttendanceStatus.EXCUSED
					: AttendanceStatus.ABSENT;
				recordRepository.save(SessionAttendanceRecord.record(
					sessionId, clubId, expectedId, status, AttendanceMethod.MANUAL, now, actorId, false));
				marks.put(expectedId, status);
			}
		}
		session.closeAttendance(actorId, now);
		sessionRepository.save(session);
		points.closed(session, marks, now);
		return buildSheet(session, actorId, null, null, 0, 50, now);
	}

	private AttendanceRowResponse editClosed(
			Session session,
			UUID targetUserId,
			UUID actorId,
			MarkAttendanceRequest request,
			AttendanceStatus newStatus,
			SessionAttendanceRecord existing,
			Set<UUID> expectedSet,
			ClubAttendanceSettings settings,
			Instant now) {
		requireClosedEditAllowed(session, actorId, settings, now);

		long currentVersion = recordVersionOf(existing);
		if (!Objects.equals(request.version(), currentVersion)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.attendance.version.record");
		}
		if (existing != null && existing.getStatus() == newStatus) {
			throw new BusinessException(ErrorCode.ATTENDANCE_UNCHANGED);
		}
		String reason = request.reason();
		if (reason.length() < REASON_MIN || reason.length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.reason")
				.withFieldError("reason", "validation.attendance.reason.size");
		}

		AttendanceStatus previousStatus = existing == null ? null : existing.getStatus();
		SessionAttendanceRecord saved;
		if (existing != null) {
			existing.updateStatus(newStatus, AttendanceMethod.MANUAL, now, actorId);
			saved = recordRepository.saveAndFlush(existing);
		}
		else {
			boolean extra = !expectedSet.contains(targetUserId);
			saved = recordRepository.saveAndFlush(SessionAttendanceRecord.record(
				session.getId(), session.getClubId(), targetUserId, newStatus, AttendanceMethod.MANUAL, now, actorId, extra));
		}
		changeRepository.save(SessionAttendanceChange.of(
			saved.getId(), actorId, now, previousStatus, newStatus, reason));
		points.edited(session, targetUserId, previousStatus, newStatus, now);
		edits.edited(session, targetUserId,
			new AttendanceEdits.Edit(saved.getId(), previousStatus, newStatus, reason, actorId));
		session.bumpAttendanceSheetVersion();
		sessionRepository.save(session);
		return buildSingleRow(session, targetUserId, saved);
	}

	private void requireClosedEditAllowed(
			Session session, UUID actorId, ClubAttendanceSettings settings, Instant now) {
		SessionViewer viewer = guard.require(Permission.ATT_06, session, actorId);
		if (viewer.editsAnytime()) {
			return;
		}
		Instant editableUntil = editableUntilOf(session, settings);
		if (editableUntil != null && !now.isBefore(editableUntil)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.editExpired");
		}
	}

	private AttendanceSheetResponse buildSheet(
			Session session,
			UUID viewerId,
			String q,
			String statusFilter,
			int page,
			int size,
			Instant now) {
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(session.getClubId());
		List<SessionAttendanceRecord> records = recordRepository.findBySessionId(session.getId());
		Map<UUID, SessionAttendanceRecord> recordByUser = new HashMap<>();
		for (SessionAttendanceRecord rec : records) {
			recordByUser.put(rec.getAccountId(), rec);
		}

		Set<UUID> allUserIds = new LinkedHashSet<>();
		if (!session.isAttendanceClosed()) {
			allUserIds.addAll(expectedAccountIdsOf(session));
		}
		for (SessionAttendanceRecord rec : records) {
			allUserIds.add(rec.getAccountId());
		}

		List<UUID> recordIds = records.stream().map(SessionAttendanceRecord::getId).toList();
		Map<UUID, List<SessionAttendanceChange>> changesByRecord = new HashMap<>();
		if (!recordIds.isEmpty()) {
			for (SessionAttendanceChange change : changeRepository.findByRecordIdInOrderByChangedAtAscIdAsc(recordIds)) {
				changesByRecord.computeIfAbsent(change.getRecordId(), k -> new ArrayList<>()).add(change);
			}
		}

		List<AbsenceRequest> sessionAbsences = absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(session.getId());
		Map<UUID, AttendanceAbsenceNoteResponse> absenceByUser = absenceNotesByUser(sessionAbsences);
		Set<UUID> excusedIds = approvedAbsenteesOf(sessionAbsences);

		Set<UUID> peopleIds = new HashSet<>(allUserIds);
		if (session.getAttendanceClosedBy() != null) {
			peopleIds.add(session.getAttendanceClosedBy());
		}
		for (SessionAttendanceRecord rec : records) {
			peopleIds.add(rec.getRecordedBy());
		}
		for (List<SessionAttendanceChange> changes : changesByRecord.values()) {
			for (SessionAttendanceChange change : changes) {
				peopleIds.add(change.getChangedBy());
			}
		}
		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(peopleIds);
		Map<UUID, String> departmentNames = guard.departmentNamesOf(session.getClubId(), allUserIds);

		int expected = 0;
		int present = 0;
		int late = 0;
		int excused = 0;
		int absent = 0;
		int unmarked = 0;
		int unmarkedExcused = 0;
		int extraCount = 0;

		List<AttendanceRowResponse> filtered = new ArrayList<>();
		String normalizedKeyword = q == null ? "" : AttendanceSearchText.normalize(q);

		for (UUID userId : allUserIds) {
			SessionAttendanceRecord rec = recordByUser.get(userId);
			boolean isExtra = rec != null && rec.isExtra();
			if (isExtra) {
				extraCount++;
			}
			else {
				expected++;
				if (rec == null) {
					unmarked++;
					if (excusedIds.contains(userId)) {
						unmarkedExcused++;
					}
				}
			}
			if (rec != null) {
				switch (rec.getStatus()) {
					case PRESENT -> present++;
					case LATE -> late++;
					case EXCUSED -> excused++;
					case ABSENT -> absent++;
				}
			}

			if (!matchesFilter(isExtra, rec, statusFilter)) {
				continue;
			}
			AttendancePersonRef person = personOf(people, userId);
			if (!normalizedKeyword.isEmpty()
					&& !AttendanceSearchText.normalize(person.fullName()).contains(normalizedKeyword)) {
				continue;
			}
			filtered.add(toRow(userId, isExtra, rec, changesByRecord, absenceByUser.get(userId), people, departmentNames));
		}

		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		filtered.sort(Comparator.comparing((AttendanceRowResponse row) -> row.person().fullName(), collator)
			.thenComparing(row -> row.person().id().toString()));

		int safePage = Math.max(0, page);
		int total = filtered.size();
		int from = Math.min(safePage * size, total);
		int to = Math.min(from + size, total);
		int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
		PageResponse<AttendanceRowResponse> rowsPage = new PageResponse<>(
			filtered.subList(from, to), safePage, size, total, totalPages);

		Instant opensAt = opensAtOf(session, settings);
		Instant editableUntil = editableUntilOf(session, settings);
		SessionViewer viewer = guard.viewerOf(session.getClubId(), viewerId);
		List<String> actions = new ArrayList<>(
			allowedActions(session, viewer, opensAt, editableUntil, now));
		if (viewer.holds(Permission.ATT_08, session)) {
			actions.add("EXPORT");
		}
		AttendancePersonRef closedBy = session.getAttendanceClosedBy() == null
			? null
			: personOf(people, session.getAttendanceClosedBy());

		return new AttendanceSheetResponse(
			new AttendanceActivityRefResponse("SESSION", session.getId(), session.getTitle()),
			null,
			List.of(),
			opensAt,
			session.getAttendanceClosedAt(),
			closedBy,
			null,
			editableUntil,
			new AttendanceCountsResponse(expected, present, late, excused, absent, unmarked, unmarkedExcused, extraCount),
			List.copyOf(actions),
			session.getAttendanceSheetVersion(),
			rowsPage);
	}

	private AttendanceRowResponse buildSingleRow(Session session, UUID userId, SessionAttendanceRecord record) {
		List<SessionAttendanceChange> changes = changeRepository
			.findByRecordIdInOrderByChangedAtAscIdAsc(List.of(record.getId()));
		Set<UUID> peopleIds = new HashSet<>();
		peopleIds.add(userId);
		peopleIds.add(record.getRecordedBy());
		for (SessionAttendanceChange change : changes) {
			peopleIds.add(change.getChangedBy());
		}
		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(peopleIds);
		AttendanceAbsenceNoteResponse absenceNote = absenceNotesByUser(
			absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(session.getId())).get(userId);
		return toRow(userId, record.isExtra(), record, Map.of(record.getId(), changes), absenceNote, people,
			guard.departmentNamesOf(session.getClubId(), Set.of(userId)));
	}

	private AttendanceRowResponse toRow(
			UUID userId,
			boolean extra,
			SessionAttendanceRecord rec,
			Map<UUID, List<SessionAttendanceChange>> changesByRecord,
			AttendanceAbsenceNoteResponse absenceNote,
			Map<UUID, AttendancePersonRef> people,
			Map<UUID, String> departmentNames) {
		AttendanceRecordDetailResponse detail = null;
		if (rec != null) {
			List<AttendanceChangeResponse> changes = changesByRecord.getOrDefault(rec.getId(), List.of()).stream()
				.map(ch -> new AttendanceChangeResponse(
					personOf(people, ch.getChangedBy()),
					ch.getChangedAt(),
					ch.getFromStatus() == null ? null : ch.getFromStatus().name(),
					ch.getToStatus().name(),
					ch.getReason()))
				.toList();
			detail = new AttendanceRecordDetailResponse(
				rec.getStatus().name(),
				rec.getMethod().name(),
				rec.getRecordedAt(),
				personOf(people, rec.getRecordedBy()),
				changes,
				recordVersionOf(rec));
		}
		return new AttendanceRowResponse(personOf(people, userId), departmentNames.get(userId), extra, detail, absenceNote);
	}

	private List<String> allowedActions(
			Session session,
			SessionViewer viewer,
			Instant opensAt,
			Instant editableUntil,
			Instant now) {
		if (session.isAttendanceClosed()) {
			boolean inTime = editableUntil == null || now.isBefore(editableUntil);
			return viewer.can(Permission.ATT_06, session) && (viewer.editsAnytime() || inTime) ? List.of("EDIT")
				: List.of();
		}
		if (now.isBefore(opensAt)) {
			return List.of();
		}
		List<String> actions = new ArrayList<>();
		if (viewer.can(Permission.ATT_05, session)) {
			actions.add("MARK");
		}
		if (viewer.can(Permission.ATT_04, session)) {
			actions.add("SHOW_QR");
		}
		if (viewer.can(Permission.ATT_06, session)) {
			actions.add("CLOSE");
		}
		return actions;
	}

	private List<UUID> expectedAccountIdsOf(Session session) {
		List<SessionRegistration> confirmed = session.getCapacity() == null
			? List.of()
			: registrationRepository.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(
				session.getId(), RegistrationStatus.CONFIRMED);
		return guard.expectedAccountIds(session, confirmed);
	}

	private static Set<UUID> approvedAbsenteesOf(List<AbsenceRequest> requests) {
		Set<UUID> excused = new HashSet<>();
		for (AbsenceRequest req : requests) {
			if (req.getStatus() == AbsenceRequestStatus.APPROVED) {
				excused.add(req.getAccountId());
			}
		}
		return excused;
	}

	private static Map<UUID, AttendanceAbsenceNoteResponse> absenceNotesByUser(List<AbsenceRequest> requests) {
		Map<UUID, AttendanceAbsenceNoteResponse> notes = new HashMap<>();
		for (AbsenceRequest req : requests) {
			if (req.getStatus() == AbsenceRequestStatus.PENDING || req.getStatus() == AbsenceRequestStatus.APPROVED) {
				notes.putIfAbsent(req.getAccountId(), new AttendanceAbsenceNoteResponse(req.getStatus().name(), req.getReason()));
			}
		}
		return notes;
	}

	private static Instant opensAtOf(Session session, ClubAttendanceSettings settings) {
		return session.getStartAt().minus(Duration.ofMinutes(settings.attendanceLeadMinutes()));
	}

	private static Instant editableUntilOf(Session session, ClubAttendanceSettings settings) {
		if (session.getAttendanceClosedAt() == null) {
			return null;
		}
		return session.getAttendanceClosedAt().plus(Duration.ofHours(settings.attendanceEditHours()));
	}

	private static long recordVersionOf(SessionAttendanceRecord record) {
		return record == null ? 0L : record.getVersion() + 1L;
	}

	private static boolean matchesFilter(boolean extra, SessionAttendanceRecord rec, String filter) {
		if (filter == null) {
			return true;
		}
		if ("UNMARKED".equals(filter)) {
			return !extra && rec == null;
		}
		if ("EXTRA".equals(filter)) {
			return extra;
		}
		return rec != null && rec.getStatus().name().equals(filter);
	}

	private static AttendanceStatus parseStatus(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return AttendanceStatus.valueOf(raw);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static AttendancePersonRef personOf(Map<UUID, AttendancePersonRef> people, UUID accountId) {
		return people.getOrDefault(accountId, new AttendancePersonRef(accountId, ""));
	}

}
