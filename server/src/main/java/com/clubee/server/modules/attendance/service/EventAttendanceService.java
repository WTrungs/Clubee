package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.attendance.dto.AttendanceActivityRefResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCandidateResponse;
import com.clubee.server.modules.attendance.dto.AttendanceChangeResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCodeResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCountsResponse;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.AttendanceRecordDetailResponse;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.dto.CloseAttendanceRequest;
import com.clubee.server.modules.attendance.dto.GuestCheckInRequest;
import com.clubee.server.modules.attendance.dto.GuestRegistrationRowResponse;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceSearchText;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.EventAttendanceChange;
import com.clubee.server.modules.attendance.entity.EventAttendanceDay;
import com.clubee.server.modules.attendance.entity.EventAttendanceRecord;
import com.clubee.server.modules.attendance.entity.EventGuestCheckIn;
import com.clubee.server.modules.attendance.repository.EventAttendanceChangeRepository;
import com.clubee.server.modules.attendance.repository.EventAttendanceDayRepository;
import com.clubee.server.modules.attendance.repository.EventAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.EventGuestCheckInRepository;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.event.api.EventAttendanceQuery;
import com.clubee.server.modules.event.api.EventGuestSummary;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.text.Collator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventAttendanceService {

	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final String HMAC_ALGORITHM = "HmacSHA256";

	private static final String DEV_FALLBACK_SECRET = "clubee-dev-attendance-qr-secret-change-in-prod";

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private static final Set<String> ALLOWED_FILTERS = Set.of(
		"PRESENT", "LATE", "EXCUSED", "ABSENT", "UNMARKED", "EXTRA");

	private final EventAttendanceQuery eventQuery;

	private final EventAttendanceDayRepository dayRepository;

	private final EventAttendanceRecordRepository recordRepository;

	private final EventAttendanceChangeRepository changeRepository;

	private final EventGuestCheckInRepository guestCheckInRepository;

	private final SessionGuard guard;

	private final AttendancePoints points;

	private final AttendanceEdits edits;

	private final Clock clock;

	private final byte[] secretKey;

	public EventAttendanceService(
			EventAttendanceQuery eventQuery,
			EventAttendanceDayRepository dayRepository,
			EventAttendanceRecordRepository recordRepository,
			EventAttendanceChangeRepository changeRepository,
			EventGuestCheckInRepository guestCheckInRepository,
			SessionGuard guard,
			AttendancePoints points,
			AttendanceEdits edits,
			Clock clock,
			@Value("${clubee.attendance.qr-secret:}") String secret,
			@Value("${clubee.attendance.require-qr-secret:false}") boolean requireQrSecret) {
		this.eventQuery = eventQuery;
		this.dayRepository = dayRepository;
		this.recordRepository = recordRepository;
		this.changeRepository = changeRepository;
		this.guestCheckInRepository = guestCheckInRepository;
		this.guard = guard;
		this.points = points;
		this.edits = edits;
		this.clock = clock;
		if (secret == null || secret.isBlank()) {
			if (requireQrSecret) {
				throw new IllegalStateException(
					"clubee.attendance.qr-secret must be configured when clubee.attendance.require-qr-secret is true");
			}
			this.secretKey = DEV_FALLBACK_SECRET.getBytes(StandardCharsets.UTF_8);
		}
		else {
			this.secretKey = secret.getBytes(StandardCharsets.UTF_8);
		}
	}

	@Transactional(readOnly = true)
	public AttendanceSheetResponse getSheet(
			UUID clubId, UUID eventId, UUID viewerId, String rawDay, String q, String statusFilter, int page, int size) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, viewerId);
		Instant now = Instant.now(clock);
		List<LocalDate> days = daysOf(event);
		LocalDate day = resolveReadDay(rawDay, days, now);

		String normalizedFilter = statusFilter == null || statusFilter.isBlank() ? null : statusFilter.strip().toUpperCase(Locale.ROOT);
		if (normalizedFilter != null && !ALLOWED_FILTERS.contains(normalizedFilter)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.filter")
				.withFieldError("status", "Bộ lọc trạng thái không hợp lệ.");
		}
		return buildSheet(event, days, day, viewerId, q, normalizedFilter, page, Math.clamp(size, 1, 200), now);
	}

	AttendanceSheetResponse fullSheet(EventAttendanceInfo event, UUID viewerId, String rawDay) {
		Instant now = Instant.now(clock);
		List<LocalDate> days = daysOf(event);
		LocalDate day = resolveReadDay(rawDay, days, now);
		return buildSheet(event, days, day, viewerId, null, null, 0, Integer.MAX_VALUE, now);
	}

	@Transactional(readOnly = true)
	public List<AttendanceCandidateResponse> listCandidates(
			UUID clubId, UUID eventId, UUID viewerId, String rawDay, String q) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, viewerId);
		if (!guard.isRosterMember(clubId, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.eventView");
		}
		Instant now = Instant.now(clock);
		List<LocalDate> days = daysOf(event);
		LocalDate day = resolveReadDay(rawDay, days, now);
		EventAttendanceDay dayState = dayRepository.findByEventIdAndDayDate(eventId, day).orElse(null);

		Set<UUID> excluded = new HashSet<>();
		if (dayState == null || !dayState.isClosed()) {
			excluded.addAll(eventQuery.seatedMemberIds(eventId));
		}
		for (EventAttendanceRecord rec : recordRepository.findByEventIdAndDayDate(eventId, day)) {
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
			UUID clubId, UUID eventId, UUID targetUserId, UUID actorId, MarkAttendanceRequest request) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, actorId);
		if (event.closed()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		List<LocalDate> days = daysOf(event);
		LocalDate day = requireWriteDay(request == null ? null : request.day(), days);
		AttendanceStatus newStatus = parseStatus(request == null ? null : request.status());
		if (newStatus == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.status")
				.withFieldError("status", "validation.attendance.status.invalid");
		}

		Instant now = Instant.now(clock);
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);
		EventAttendanceDay dayState = getOrCreateLockedDay(eventId, clubId, day, now);
		EventAttendanceRecord existing = recordRepository
			.findByEventIdAndDayDateAndAccountId(eventId, day, targetUserId)
			.orElse(null);

		List<UUID> seatedIds = eventQuery.seatedMemberIds(eventId);
		if (existing == null && !seatedIds.contains(targetUserId) && !guard.isRosterMember(clubId, targetUserId)) {
			throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
		}

		long expectedVersion = request.version() == null ? -1L : request.version();
		long actualVersion = recordVersionOf(existing);

		if (dayState.isClosed()) {
			boolean isBoard = guard.managesEventAttendance(clubId, actorId);
			boolean isLeadOrBoard = eventQuery.isEventLeadOrBoard(clubId, eventId, actorId);
			if (!isLeadOrBoard) {
				throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.editClosed");
			}
			Instant editableUntil = dayState.getClosedAt().plus(Duration.ofHours(settings.attendanceEditHours()));
			if (!isBoard && now.isAfter(editableUntil)) {
				throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.editExpired");
			}
			if (expectedVersion != actualVersion) {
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
			AttendanceStatus fromStatus = existing == null ? null : existing.getStatus();
			EventAttendanceRecord saved;
			if (existing == null) {
				boolean extra = !seatedIds.contains(targetUserId);
				saved = recordRepository.saveAndFlush(EventAttendanceRecord.record(
					eventId, clubId, day, targetUserId, newStatus, AttendanceMethod.MANUAL, extra, actorId, now));
			}
			else {
				existing.updateManual(newStatus, actorId, now);
				saved = recordRepository.saveAndFlush(existing);
			}
			changeRepository.save(EventAttendanceChange.of(saved.getId(), fromStatus, newStatus, reason, actorId, now));
			points.edited(event, day, targetUserId, fromStatus, newStatus, dayState.getClosedAt(), now);
			edits.edited(event, day, targetUserId,
				new AttendanceEdits.Edit(saved.getId(), fromStatus, newStatus, reason, actorId));
			dayState.bumpSheetVersion();
			dayRepository.saveAndFlush(dayState);
			return toRow(targetUserId, saved);
		}

		Instant opensAt = opensAtOf(event, day, settings);
		if (now.isBefore(opensAt)) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}
		if (expectedVersion != actualVersion) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.attendance.version.record");
		}
		EventAttendanceRecord saved;
		if (existing == null) {
			boolean extra = !seatedIds.contains(targetUserId);
			saved = recordRepository.saveAndFlush(EventAttendanceRecord.record(
				eventId, clubId, day, targetUserId, newStatus, AttendanceMethod.MANUAL, extra, actorId, now));
		}
		else {
			existing.updateManual(newStatus, actorId, now);
			saved = recordRepository.saveAndFlush(existing);
		}
		dayState.bumpSheetVersion();
		dayRepository.saveAndFlush(dayState);
		return toRow(targetUserId, saved);
	}

	@Transactional
	public AttendanceSheetResponse closeAttendance(
			UUID clubId, UUID eventId, UUID actorId, CloseAttendanceRequest request) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, actorId);
		if (!eventQuery.isEventLeadOrBoard(clubId, eventId, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.eventClose");
		}
		if (event.closed()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (request == null || !"CLOSE".equals(request.action())) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.action")
				.withFieldError("action", "Thao tác phải là CLOSE.");
		}
		List<LocalDate> days = daysOf(event);
		LocalDate day = requireWriteDay(request.day(), days);

		Instant now = Instant.now(clock);
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);
		if (now.isBefore(opensAtOf(event, day, settings))) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}

		EventAttendanceDay dayState = getOrCreateLockedDay(eventId, clubId, day, now);
		if (dayState.isClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		if (!Objects.equals(request.version(), dayState.getSheetVersion())) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.attendance.version.sheet");
		}

		List<EventAttendanceRecord> existing = recordRepository.findByEventIdAndDayDate(eventId, day);
		Map<UUID, AttendanceStatus> marks = new HashMap<>();
		for (EventAttendanceRecord r : existing) {
			marks.put(r.getAccountId(), r.getStatus());
		}
		for (UUID seatedId : eventQuery.seatedMemberIds(eventId)) {
			if (!marks.containsKey(seatedId)) {
				recordRepository.save(EventAttendanceRecord.record(
					eventId, clubId, day, seatedId, AttendanceStatus.ABSENT, AttendanceMethod.MANUAL, false, actorId, now));
				marks.put(seatedId, AttendanceStatus.ABSENT);
			}
		}
		dayState.close(actorId, now);
		dayRepository.saveAndFlush(dayState);
		points.closed(event, day, marks, now);
		return buildSheet(event, days, day, actorId, null, null, 0, 50, now);
	}

	@Transactional(readOnly = true)
	public AttendanceCodeResponse currentCode(UUID clubId, UUID eventId, UUID actorId, String rawDay) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, actorId);
		if (event.closed()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		Instant now = Instant.now(clock);
		List<LocalDate> days = daysOf(event);
		LocalDate day = resolveReadDay(rawDay, days, now);
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);
		if (now.isBefore(opensAtOf(event, day, settings))) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}
		EventAttendanceDay dayState = dayRepository.findByEventIdAndDayDate(eventId, day).orElse(null);
		if (dayState != null && dayState.isClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		int rotate = settings.attendanceQrRotateSeconds();
		long bucket = now.getEpochSecond() / rotate;
		Instant expiresAt = Instant.ofEpochSecond((bucket + 1) * rotate);
		String code = sign(eventId, day, bucket);
		String payload = "clubee://attendance?type=EVENT&club=" + clubId + "&id=" + eventId
			+ "&code=" + code + "&day=" + day;
		return new AttendanceCodeResponse(day.toString(), payload, expiresAt, rotate);
	}

	@Transactional
	public AttendanceCheckInResponse checkIn(
			UUID clubId, UUID eventId, UUID accountId, AttendanceCheckInRequest request) {
		String rawCode = request == null ? "" : request.code();
		if (rawCode.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_CODE);
		}
		EventAttendanceInfo event = eventQuery.findEvent(clubId, eventId).orElse(null);
		if (event == null || !event.availableForAttendance()) {
			throw new BusinessException(ErrorCode.INVALID_CODE);
		}
		Instant now = Instant.now(clock);
		List<LocalDate> days = daysOf(event);
		LocalDate day;
		if (request.day() != null && !request.day().isBlank()) {
			day = parseDay(request.day());
			if (day == null || !days.contains(day)) {
				throw new BusinessException(ErrorCode.INVALID_CODE);
			}
		}
		else {
			day = resolveReadDay(null, days, now);
		}
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);
		int rotate = settings.attendanceQrRotateSeconds();
		long currentBucket = now.getEpochSecond() / rotate;
		boolean validCode = constantTimeEquals(rawCode, sign(eventId, day, currentBucket))
			|| constantTimeEquals(rawCode, sign(eventId, day, currentBucket - 1));
		if (!validCode) {
			throw new BusinessException(ErrorCode.INVALID_CODE);
		}

		guard.requireRosterMember(clubId, accountId);
		if (event.closed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		if (now.isBefore(opensAtOf(event, day, settings))) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}

		EventAttendanceDay dayState = getOrCreateLockedDay(eventId, clubId, day, now);
		if (dayState.isClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}

		Optional<EventAttendanceRecord> existingOpt = recordRepository
			.findByEventIdAndDayDateAndAccountId(eventId, day, accountId);
		AttendanceActivityRefResponse activityRef = new AttendanceActivityRefResponse("EVENT", eventId, event.name());
		if (existingOpt.isPresent()) {
			EventAttendanceRecord rec = existingOpt.get();
			return new AttendanceCheckInResponse(
				activityRef, event.clubName(), day.toString(), rec.getStatus().name(), rec.getRecordedAt(), true);
		}

		Instant dayStart = dayStartOf(event, day);
		AttendanceStatus status = now.isAfter(dayStart) ? AttendanceStatus.LATE : AttendanceStatus.PRESENT;
		boolean extra = !eventQuery.seatedMemberIds(eventId).contains(accountId);
		EventAttendanceRecord saved = recordRepository.save(EventAttendanceRecord.record(
			eventId, clubId, day, accountId, status, AttendanceMethod.QR, extra, accountId, now));
		dayState.bumpSheetVersion();
		dayRepository.saveAndFlush(dayState);
		return new AttendanceCheckInResponse(
			activityRef, event.clubName(), day.toString(), saved.getStatus().name(), saved.getRecordedAt(), false);
	}

	@Transactional(readOnly = true)
	public List<GuestRegistrationRowResponse> listGuestRegistrations(
			UUID clubId, UUID eventId, UUID viewerId, String q, String rawDay) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, viewerId);
		List<LocalDate> days = daysOf(event);
		LocalDate day;
		if (rawDay != null && !rawDay.isBlank()) {
			day = requireWriteDay(rawDay, days);
		}
		else {
			day = days.getFirst();
		}

		Map<UUID, Instant> checkIns = new HashMap<>();
		for (EventGuestCheckIn ci : guestCheckInRepository.findByEventIdAndDayDate(eventId, day)) {
			checkIns.put(ci.getRegistrationId(), ci.getCheckedInAt());
		}

		String rawQuery = q == null ? "" : q.strip();
		String normalizedNameQuery = AttendanceSearchText.normalize(rawQuery);
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		List<GuestRegistrationRowResponse> rows = new ArrayList<>();
		for (EventGuestSummary guest : eventQuery.listGuestRegistrations(eventId)) {
			if (!rawQuery.isEmpty() && !matchesGuest(guest, rawQuery, normalizedNameQuery)) {
				continue;
			}
			Instant checkedAt = checkIns.get(guest.registrationId());
			rows.add(toGuestRow(guest, checkedAt));
		}
		rows.sort(Comparator.comparing(GuestRegistrationRowResponse::fullName, collator));
		return rows;
	}

	@Transactional
	public GuestRegistrationRowResponse checkInGuest(
			UUID clubId, UUID eventId, UUID registrationId, UUID actorId, GuestCheckInRequest request) {
		EventAttendanceInfo event = requireEventForOrganizer(clubId, eventId, actorId);
		if (event.closed()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		List<LocalDate> days = daysOf(event);
		LocalDate day = requireWriteDay(request == null ? null : request.day(), days);

		EventGuestSummary guest = eventQuery.findGuestRegistration(eventId, registrationId)
			.orElseThrow(() -> new BusinessException(ErrorCode.GUEST_NOT_FOUND));
		if (!guest.holdsSeat()) {
			throw new BusinessException(ErrorCode.GUEST_NOT_SEATED);
		}

		Instant now = Instant.now(clock);
		ClubAttendanceSettings settings = guard.attendanceSettingsOf(clubId);
		if (now.isBefore(opensAtOf(event, day, settings))) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}

		EventAttendanceDay dayState = getOrCreateLockedDay(eventId, clubId, day, now);
		if (dayState.isClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		if (guestCheckInRepository.findByEventIdAndDayDateAndRegistrationId(eventId, day, registrationId).isPresent()) {
			throw new BusinessException(ErrorCode.ALREADY_CHECKED_IN);
		}

		EventGuestCheckIn saved = guestCheckInRepository.save(
			EventGuestCheckIn.of(eventId, clubId, day, registrationId, actorId, now));
		return toGuestRow(guest, saved.getCheckedInAt());
	}

	EventAttendanceInfo requireEventForOrganizer(UUID clubId, UUID eventId, UUID viewerId) {
		EventAttendanceInfo event = eventQuery.findEvent(clubId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!eventQuery.isOrganizer(clubId, eventId, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.eventView");
		}
		if (!event.availableForAttendance()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_UNAVAILABLE);
		}
		return event;
	}

	private EventAttendanceDay getOrCreateLockedDay(UUID eventId, UUID clubId, LocalDate day, Instant now) {
		dayRepository.insertIfAbsent(UUID.randomUUID(), eventId, clubId, day, now);
		return dayRepository.findByEventIdAndDayDateForUpdate(eventId, day)
			.orElseGet(() -> dayRepository.saveAndFlush(EventAttendanceDay.open(eventId, clubId, day)));
	}

	private static long recordVersionOf(EventAttendanceRecord record) {
		return record == null ? 0L : record.getVersion() + 1L;
	}

	private AttendanceSheetResponse buildSheet(
			EventAttendanceInfo event,
			List<LocalDate> days,
			LocalDate day,
			UUID viewerId,
			String q,
			String statusFilter,
			int page,
			int size,
			Instant now) {
		EventAttendanceDay dayState = dayRepository.findByEventIdAndDayDate(event.id(), day).orElse(null);
		List<EventAttendanceRecord> records = recordRepository.findByEventIdAndDayDate(event.id(), day);
		Map<UUID, EventAttendanceRecord> recordByUser = new HashMap<>();
		for (EventAttendanceRecord r : records) {
			recordByUser.put(r.getAccountId(), r);
		}

		Set<UUID> allUsers = new LinkedHashSet<>();
		if (dayState == null || !dayState.isClosed()) {
			allUsers.addAll(eventQuery.seatedMemberIds(event.id()));
		}
		for (EventAttendanceRecord r : records) {
			allUsers.add(r.getAccountId());
		}

		List<UUID> recordIds = records.stream().map(EventAttendanceRecord::getId).toList();
		Map<UUID, List<EventAttendanceChange>> changesByRec = new HashMap<>();
		if (!recordIds.isEmpty()) {
			for (EventAttendanceChange ch : changeRepository.findByRecordIdInOrderByChangedAtDescIdDesc(recordIds)) {
				changesByRec.computeIfAbsent(ch.getRecordId(), k -> new ArrayList<>()).add(ch);
			}
		}

		Set<UUID> peopleIds = new HashSet<>(allUsers);
		for (EventAttendanceRecord r : records) {
			if (r.getRecordedBy() != null) {
				peopleIds.add(r.getRecordedBy());
			}
		}
		changesByRec.values().forEach(list -> list.forEach(c -> peopleIds.add(c.getChangedBy())));
		if (dayState != null && dayState.getClosedBy() != null) {
			peopleIds.add(dayState.getClosedBy());
		}
		Map<UUID, AttendancePersonRef> people = guard.personRefsOf(peopleIds);
		Map<UUID, String> departmentNames = guard.departmentNamesOf(event.clubId(), allUsers);

		int expected = 0;
		int present = 0;
		int late = 0;
		int excused = 0;
		int absent = 0;
		int unmarked = 0;
		int extraCount = 0;

		List<AttendanceRowResponse> allRows = new ArrayList<>();
		for (UUID uid : allUsers) {
			EventAttendanceRecord rec = recordByUser.get(uid);
			boolean isExtra = rec != null && rec.isExtra();
			if (!isExtra) {
				expected++;
			}
			else {
				extraCount++;
			}
			if (rec == null) {
				unmarked++;
			}
			else {
				switch (rec.getStatus()) {
					case PRESENT -> present++;
					case LATE -> late++;
					case EXCUSED -> excused++;
					case ABSENT -> absent++;
				}
			}
			allRows.add(toRow(uid, rec, people, changesByRec.getOrDefault(rec == null ? null : rec.getId(), List.of()),
				departmentNames.get(uid)));
		}

		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		allRows.sort(Comparator.comparing(r -> r.person().fullName(), collator));

		String keyword = q == null ? "" : AttendanceSearchText.normalize(q);
		List<AttendanceRowResponse> filtered = allRows.stream()
			.filter(row -> keyword.isEmpty() || AttendanceSearchText.normalize(row.person().fullName()).contains(keyword))
			.filter(row -> matchesFilter(row, statusFilter))
			.toList();

		int safePage = Math.max(0, page);
		int total = filtered.size();
		int from = Math.min(safePage * size, total);
		int to = Math.min(from + size, total);
		int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);

		ClubAttendanceSettings settings = guard.attendanceSettingsOf(event.clubId());
		Instant opensAt = opensAtOf(event, day, settings);
		boolean isClosedDay = dayState != null && dayState.isClosed();
		Instant closedAt = isClosedDay ? dayState.getClosedAt() : null;
		AttendancePersonRef closedBy = isClosedDay && dayState.getClosedBy() != null
			? people.getOrDefault(dayState.getClosedBy(), new AttendancePersonRef(dayState.getClosedBy(), ""))
			: null;
		Instant editableUntil = isClosedDay ? closedAt.plus(Duration.ofHours(settings.attendanceEditHours())) : null;
		String readOnlyReason = event.closed() ? "Sự kiện đã đóng nên danh sách điểm danh chỉ xem được." : null;

		boolean isLeadOrBoard = eventQuery.isEventLeadOrBoard(event.clubId(), event.id(), viewerId);
		List<String> actions = new ArrayList<>();
		if (!event.closed()) {
			if (!isClosedDay && !now.isBefore(opensAt)) {
				actions.add("MARK");
				actions.add("SHOW_QR");
				if (isLeadOrBoard) {
					actions.add("CLOSE");
				}
			}
			else if (isClosedDay) {
				boolean isBoard = guard.managesEventAttendance(event.clubId(), viewerId);
				if (isBoard || (isLeadOrBoard && editableUntil != null && !now.isAfter(editableUntil))) {
					actions.add("EDIT");
				}
			}
		}
		if (eventQuery.canExport(event.clubId(), event.id(), viewerId)) {
			actions.add("EXPORT");
		}

		return new AttendanceSheetResponse(
			new AttendanceActivityRefResponse("EVENT", event.id(), event.name()),
			day.toString(),
			days.stream().map(LocalDate::toString).toList(),
			opensAt,
			closedAt,
			closedBy,
			readOnlyReason,
			editableUntil,
			new AttendanceCountsResponse(expected, present, late, excused, absent, unmarked, 0, extraCount),
			List.copyOf(actions),
			dayState == null ? 0L : dayState.getSheetVersion(),
			new PageResponse<>(filtered.subList(from, to), safePage, size, total, totalPages));
	}

	private AttendanceRowResponse toRow(UUID userId, EventAttendanceRecord rec) {
		List<EventAttendanceChange> changes = rec == null ? List.of()
			: changeRepository.findByRecordIdOrderByChangedAtDescIdDesc(rec.getId());
		Set<UUID> ids = new HashSet<>();
		ids.add(userId);
		if (rec != null && rec.getRecordedBy() != null) {
			ids.add(rec.getRecordedBy());
		}
		changes.forEach(c -> ids.add(c.getChangedBy()));
		return toRow(userId, rec, guard.personRefsOf(ids), changes,
			rec == null ? null : guard.departmentNamesOf(rec.getClubId(), Set.of(userId)).get(userId));
	}

	private static AttendanceRowResponse toRow(
			UUID userId,
			EventAttendanceRecord rec,
			Map<UUID, AttendancePersonRef> people,
			List<EventAttendanceChange> changes,
			String departmentName) {
		AttendancePersonRef person = people.getOrDefault(userId, new AttendancePersonRef(userId, ""));
		AttendanceRecordDetailResponse detail = null;
		if (rec != null) {
			AttendancePersonRef recorder = rec.getRecordedBy() == null ? null
				: people.getOrDefault(rec.getRecordedBy(), new AttendancePersonRef(rec.getRecordedBy(), ""));
			List<AttendanceChangeResponse> mappedChanges = changes.stream()
				.map(c -> new AttendanceChangeResponse(
					people.getOrDefault(c.getChangedBy(), new AttendancePersonRef(c.getChangedBy(), "")),
					c.getChangedAt(),
					c.getFromStatus() == null ? null : c.getFromStatus().name(),
					c.getToStatus().name(),
					c.getReason()))
				.toList();
			detail = new AttendanceRecordDetailResponse(
				rec.getStatus().name(), rec.getMethod().name(), rec.getRecordedAt(), recorder, mappedChanges, recordVersionOf(rec));
		}
		return new AttendanceRowResponse(person, departmentName, rec != null && rec.isExtra(), detail, null);
	}

	private static boolean matchesFilter(AttendanceRowResponse row, String filter) {
		if (filter == null) {
			return true;
		}
		if ("UNMARKED".equals(filter)) {
			return row.record() == null;
		}
		if ("EXTRA".equals(filter)) {
			return row.extra();
		}
		return row.record() != null && filter.equals(row.record().status());
	}

	static List<LocalDate> daysOf(EventAttendanceInfo event) {
		LocalDate start = event.startAt().atZone(VN_ZONE).toLocalDate();
		LocalDate end = event.endAt().minusMillis(1).atZone(VN_ZONE).toLocalDate();
		List<LocalDate> result = new ArrayList<>();
		for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
			result.add(d);
		}
		return result.isEmpty() ? List.of(start) : result;
	}

	private static LocalDate resolveReadDay(String rawDay, List<LocalDate> days, Instant now) {
		if (rawDay != null && !rawDay.isBlank()) {
			LocalDate parsed = parseDay(rawDay);
			if (parsed == null || !days.contains(parsed)) {
				throw new BusinessException(ErrorCode.VALIDATION)
					.withDetail("error.attendance.validation.day")
					.withFieldError("day", "error.attendance.validation.day");
			}
			return parsed;
		}
		LocalDate today = now.atZone(VN_ZONE).toLocalDate();
		if (days.contains(today)) {
			return today;
		}
		return today.isBefore(days.getFirst()) ? days.getFirst() : days.getLast();
	}

	private static LocalDate requireWriteDay(String rawDay, List<LocalDate> days) {
		LocalDate parsed = parseDay(rawDay);
		if (parsed == null || !days.contains(parsed)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.attendance.validation.day")
				.withFieldError("day", "error.attendance.validation.day");
		}
		return parsed;
	}

	private static LocalDate parseDay(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(raw.strip());
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

	private static Instant dayStartOf(EventAttendanceInfo event, LocalDate day) {
		ZonedDateTime startZoned = event.startAt().atZone(VN_ZONE);
		if (day.equals(startZoned.toLocalDate())) {
			return event.startAt();
		}
		LocalTime startTime = startZoned.toLocalTime();
		return ZonedDateTime.of(day, startTime, VN_ZONE).toInstant();
	}

	static Instant opensAtOf(EventAttendanceInfo event, LocalDate day, ClubAttendanceSettings settings) {
		LocalDate firstDay = event.startAt().atZone(VN_ZONE).toLocalDate();
		if (day.equals(firstDay)) {
			return event.startAt().minus(Duration.ofMinutes(settings.attendanceLeadMinutes()));
		}
		return day.atStartOfDay(VN_ZONE).toInstant();
	}

	private static AttendanceStatus parseStatus(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return AttendanceStatus.valueOf(raw.strip().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private String sign(UUID eventId, LocalDate day, long bucket) {
		try {
			Mac mac = Mac.getInstance(HMAC_ALGORITHM);
			mac.init(new SecretKeySpec(secretKey, HMAC_ALGORITHM));
			byte[] digest = mac.doFinal((eventId + ":" + day + ":" + bucket).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest, 0, 8);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Unable to compute QR HMAC", ex);
		}
	}

	private static boolean constantTimeEquals(String a, String b) {
		if (a == null || b == null) {
			return false;
		}
		return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
	}

	private static boolean matchesGuest(EventGuestSummary guest, String rawQuery, String normalizedName) {
		if (guest.code() != null && guest.code().equalsIgnoreCase(rawQuery)) {
			return true;
		}
		if (guest.email() != null && guest.email().equalsIgnoreCase(rawQuery)) {
			return true;
		}
		if (guest.phone() != null && guest.phone().equals(rawQuery)) {
			return true;
		}
		return !normalizedName.isEmpty() && AttendanceSearchText.normalize(guest.fullName()).contains(normalizedName);
	}

	private static GuestRegistrationRowResponse toGuestRow(EventGuestSummary guest, Instant checkedInAt) {
		return new GuestRegistrationRowResponse(
			guest.registrationId(),
			guest.fullName(),
			maskEmail(guest.email()),
			maskPhone(guest.phone()),
			guest.code(),
			guest.status(),
			checkedInAt != null,
			checkedInAt);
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
