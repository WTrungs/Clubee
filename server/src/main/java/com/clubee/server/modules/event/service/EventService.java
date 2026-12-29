package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.NewActivityGate;
import com.clubee.server.modules.event.dto.CoHostClubRef;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.dto.EventDetailResponse;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.EventSummaryResponse;
import com.clubee.server.modules.event.dto.EventTransitionRequest;
import com.clubee.server.modules.event.dto.MyEventRegistrationResponse;
import com.clubee.server.modules.event.dto.RescheduleEventRequest;
import com.clubee.server.modules.event.dto.ScheduleChangeResponse;
import com.clubee.server.modules.event.dto.StaffCandidateResponse;
import com.clubee.server.modules.event.entity.CancelKind;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventScheduleChange;
import com.clubee.server.modules.event.entity.EventSearchText;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventScheduleChangeRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.finance.api.EventFundState;
import com.clubee.server.modules.finance.api.EventFunds;
import com.clubee.server.modules.member.api.MembershipView;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Collator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class EventService {

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private static final long MAX_COVER_BYTES = 15L * 1024 * 1024;

	private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	private final EventRepository eventRepository;

	private final EventScheduleChangeRepository scheduleChangeRepository;

	private final EventRegistrationRepository registrationRepository;

	private final EventCoHostRepository coHostRepository;

	private final FileStorage fileStorage;

	private final EventGuard guard;

	private final EventRolePoints rolePoints;

	private final EventNotices notices;

	private final EventFunds eventFunds;

	private final NewActivityGate activityGate;

	private final Clock clock;
	private final ClubMutationLock locks;
	private final com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;
	private final com.clubee.server.modules.term.api.TermApi terms;

	@Transactional(readOnly = true)
	public PageResponse<EventSummaryResponse> list(
			UUID clubId, UUID viewerId, List<String> statuses, String q, UUID termId, int page, int size) {
		boolean rosterMember = guard.isRosterMember(clubId, viewerId);
		Instant now = Instant.now(clock);
		List<Event> all = eventRepository.findByClubIdOrderByStartAtDescIdDesc(clubId);
		if (!rosterMember) {
			boolean staffInClub = all.stream().anyMatch(e -> guard.isEventStaff(e.getId(), viewerId));
			if (!staffInClub) {
				throw new BusinessException(ErrorCode.NOT_A_MEMBER);
			}
		}
		String keyword = q == null ? "" : EventSearchText.normalize(q);
		Set<String> statusSet = statuses == null ? Set.of() : new HashSet<>(statuses);
		var term = termId == null ? null : terms.findById(clubId, termId)
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION));
		var zone = java.time.ZoneId.of("Asia/Ho_Chi_Minh");
		var termStart = term == null ? null : term.startOn().atStartOfDay(zone).toInstant();
		var until = term == null ? null : term.endOn().plusDays(1).atStartOfDay(zone).toInstant();

		List<Event> visible = new ArrayList<>();
		for (Event event : all) {
			if (term != null && !overlaps(event.getStartAt(), event.getEndAt(), termStart, until)) {
				continue;
			}
			if (!rosterMember && !guard.isEventStaff(event.getId(), viewerId)) {
				continue;
			}
			if (!canViewEvent(event, viewerId, now)) {
				continue;
			}
			EventStatus eff = event.effectiveStatus(now);
			if (!statusSet.isEmpty() && !statusSet.contains(eff.name())) {
				continue;
			}
			if (!keyword.isEmpty() && !event.getSearchText().contains(keyword)) {
				continue;
			}
			visible.add(event);
		}

		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		int total = visible.size();
		int from = Math.min(safePage * safeSize, total);
		int to = Math.min(from + safeSize, total);
		int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
		List<Event> slice = visible.subList(from, to);

		List<UUID> eventIds = slice.stream().map(Event::getId).toList();
		Map<UUID, List<EventRegistration>> regsByEvent = new HashMap<>();
		if (!eventIds.isEmpty()) {
			for (EventRegistration reg : registrationRepository.findActiveByEventIds(eventIds)) {
				regsByEvent.computeIfAbsent(reg.getEventId(), k -> new ArrayList<>()).add(reg);
			}
		}

		Set<UUID> peopleIds = new HashSet<>();
		for (Event event : slice) {
			if (event.getLeadAccountId() != null) {
				peopleIds.add(event.getLeadAccountId());
			}
		}
		Map<UUID, EventPersonRef> people = guard.personRefsOf(peopleIds);
		ClubActivitySettings settings = guard.activitySettingsOf(clubId);

		List<EventSummaryResponse> content = slice.stream()
			.map(e -> toSummary(e, viewerId, regsByEvent.getOrDefault(e.getId(), List.of()), people, settings, now))
			.toList();
		return new PageResponse<>(content, safePage, safeSize, total, totalPages);
	}

	static boolean overlaps(Instant start, Instant end, Instant from, Instant until) {
		return start.isBefore(until) && end.isAfter(from);
	}

	@Transactional(readOnly = true)
	public EventDetailResponse get(UUID clubId, UUID eventId, UUID viewerId) {
		Instant now = Instant.now(clock);
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.EVENT_NOT_FOUND);
			});
		boolean rosterOrStaff = guard.isRosterMember(clubId, viewerId) || guard.isEventStaff(eventId, viewerId);
		CoHostClubRef coHostClub = rosterOrStaff ? null : findCoHostBoardClub(eventId, viewerId);
		if (!rosterOrStaff && coHostClub == null) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		if (!canViewEvent(event, viewerId, now)) {
			throw new BusinessException(ErrorCode.EVENT_NOT_FOUND);
		}
		return toDetail(event, viewerId, now, coHostClub);
	}

	@Transactional(readOnly = true)
	public List<StaffCandidateResponse> listLeadCandidates(UUID clubId, UUID viewerId, String q) {
		guard.requireRosterMember(clubId, viewerId);
		if (!guard.canCreateEvent(clubId, viewerId) && !guard.canApproveEvent(clubId, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.create");
		}
		return searchWorkingMembers(clubId, q);
	}

	@Transactional
	public EventDetailResponse create(UUID clubId, UUID actorId, CreateEventRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		boolean canCreate = guard.canCreateEvent(clubId, actorId);
		boolean canApprove = guard.canApproveEvent(clubId, actorId);
		if (!canCreate && !guard.isActiveMember(clubId, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.create");
		}
		activityGate.requireOpen(clubId);

		Instant now = Instant.now(clock);
		Map<String, String> errors = new LinkedHashMap<>();
		if (request.name().length() < 3 || request.name().length() > 150) {
			errors.put("name", "Tên sự kiện cần từ 3 đến 150 ký tự.");
		}
		if (request.description().length() > 5000) {
			errors.put("description", "Mô tả tối đa 5000 ký tự.");
		}
		if (request.startAt() == null || !request.startAt().isAfter(now)) {
			errors.put("startAt", "Thời điểm bắt đầu phải sau hiện tại.");
		}
		if (request.endAt() == null || (request.startAt() != null && !request.endAt().isAfter(request.startAt()))) {
			errors.put("endAt", "Thời điểm kết thúc phải sau bắt đầu.");
		}
		EventFormat format = parseFormat(request.format());
		if (format == null) {
			errors.put("format", "Chọn hình thức OFFLINE, ONLINE hoặc HYBRID.");
		}
		if (format != EventFormat.ONLINE && request.location().isEmpty()) {
			errors.put("location", "Nhập địa điểm tổ chức.");
		}
		if (request.location().length() > 200) {
			errors.put("location", "Địa điểm tối đa 200 ký tự.");
		}
		if (format != EventFormat.OFFLINE && (request.onlineUrl() == null || !request.onlineUrl().matches("^https?://\\S+$"))) {
			errors.put("onlineUrl", "Nhập đường dẫn tham gia trực tuyến hợp lệ.");
		}
		if (request.capacity() != null && (request.capacity() < 1 || request.capacity() > 99999)) {
			errors.put("capacity", "Số chỗ phải là số nguyên dương.");
		}
		if (request.registrationDeadline() != null && request.startAt() != null
				&& !request.registrationDeadline().isBefore(request.startAt())) {
			errors.put("registrationDeadline", "Hạn đăng ký phải trước giờ bắt đầu.");
		}

		EventStatus initialStatus;
		UUID approverId = null;
		UUID leadId = request.leadUserId();
		if (canCreate && canApprove) {
			initialStatus = EventStatus.APPROVED;
			approverId = actorId;
			if (leadId == null) {
				leadId = actorId;
			}
		}
		else {
			initialStatus = EventStatus.DRAFT;
		}

		if (leadId != null && !guard.isActiveMember(clubId, leadId)) {
			errors.put("leadUserId", "Trưởng BTC phải là thành viên Thử việc hoặc Chính thức.");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		String clubName = guard.resolveClubName(clubId, actorId);
		Event saved = eventRepository.saveAndFlush(Event.create(
			clubId, clubName, request.name(), request.description(),
			request.startAt(), request.endAt(), format, request.location(), request.onlineUrl(),
			request.capacity(), request.registrationDeadline(),
			Boolean.TRUE.equals(request.openToGuests()), Boolean.TRUE.equals(request.publicActivity()),
			initialStatus, actorId, approverId, leadId));
		if (initialStatus == EventStatus.APPROVED) {
			eventFunds.ensure(clubId, saved.getId());
			positionRecorder.grant(clubId, actorId, leadId, com.clubee.server.modules.org.api.PositionRole.EVENT_LEAD,
				saved.getId(), saved.getId(), clubId, "Phân công Trưởng BTC");
			notices.leadChosen(saved, actorId);
		}
		return toDetail(saved, actorId, now);
	}

	@Transactional
	public EventDetailResponse transition(UUID clubId, UUID eventId, UUID actorId, EventTransitionRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Instant now = Instant.now(clock);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.filter(e -> canViewEvent(e, actorId, now))
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventGuard.requireVersion(request.version(), event.getVersion());

		EventStatus current = event.effectiveStatus(now);
		switch (request.action()) {
			case "SUBMIT" -> {
				if (!event.getProposerId().equals(actorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.create");
				}
				if (current != EventStatus.DRAFT) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				event.submit();
			}
			case "APPROVE" -> {
				if (!guard.canApproveEvent(clubId, actorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.approve");
				}
				if (current != EventStatus.PENDING_APPROVAL) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				UUID leadId = request.leadUserId() != null
					? request.leadUserId()
					: (event.getLeadAccountId() != null ? event.getLeadAccountId() : event.getProposerId());
				if (leadId == null || !guard.isActiveMember(clubId, leadId)) {
					throw new BusinessException(ErrorCode.VALIDATION)
						.withDetail("error.event.validation")
						.withFieldError("leadUserId", "Chọn Trưởng BTC là thành viên đang hoạt động.");
				}
				event.approve(actorId, leadId);
				eventFunds.ensure(clubId, eventId);
				notices.leadChosen(event, actorId);
			}
			case "REJECT" -> {
				if (!guard.canApproveEvent(clubId, actorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.approve");
				}
				if (current != EventStatus.PENDING_APPROVAL) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				requireReason(request.reason());
				event.reject(actorId, request.reason());
			}
			case "OPEN_REGISTRATION" -> {
				if (!guard.canRunEvent(event, actorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.run");
				}
				if (current != EventStatus.APPROVED) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				event.openRegistration();
			}
			case "CANCEL" -> {
				if (!guard.can(event, actorId, "EVT-03")) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.create");
				}
				if (!current.isCancellable()) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				requireReason(request.reason());
				event.cancel(request.reason());
				notices.cancelled(
					event, registrationRepository.findActiveByEventId(eventId), request.reason(), actorId);
			}
			case "CLOSE" -> {
				if (current != EventStatus.ENDED) {
					throw new BusinessException(ErrorCode.INVALID_TRANSITION);
				}
				if (!guard.can(event, actorId, "EVT-09")) {
					throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.run");
				}
				requireSettledFund(eventId);
				event.close();
				rolePoints.closed(event, now);
			}
			default -> throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.validation");
		}
		event = eventRepository.saveAndFlush(event);
		if ("APPROVE".equals(request.action())) positionRecorder.grant(clubId, actorId, event.getLeadAccountId(),
			com.clubee.server.modules.org.api.PositionRole.EVENT_LEAD, eventId, eventId, clubId, "Duyệt phân công Trưởng BTC");
		if ("CLOSE".equals(request.action()) || "CANCEL".equals(request.action())) positionRecorder.finishEvent(clubId, actorId, eventId,
			request.reason() == null || request.reason().isBlank() ? "Đóng sự kiện" : request.reason());
		return toDetail(event, actorId, now);
	}

	@Transactional
	public EventDetailResponse reschedule(UUID clubId, UUID eventId, UUID actorId, RescheduleEventRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Instant now = Instant.now(clock);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.filter(e -> canViewEvent(e, actorId, now))
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.canRunEvent(event, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.run");
		}
		EventGuard.requireVersion(request.version(), event.getVersion());

		EventStatus current = event.effectiveStatus(now);
		if (current != EventStatus.APPROVED && current != EventStatus.REGISTRATION_OPEN) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION);
		}
		Map<String, String> errors = new LinkedHashMap<>();
		if (request.startAt() == null || !request.startAt().isAfter(now)) {
			errors.put("startAt", "Thời điểm bắt đầu mới phải sau hiện tại.");
		}
		if (request.endAt() == null || (request.startAt() != null && !request.endAt().isAfter(request.startAt()))) {
			errors.put("endAt", "Thời điểm kết thúc mới phải sau bắt đầu.");
		}
		if (request.registrationDeadline() != null && request.startAt() != null
				&& !request.registrationDeadline().isBefore(request.startAt())) {
			errors.put("registrationDeadline", "Hạn đăng ký phải trước giờ bắt đầu.");
		}
		if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
			errors.put("reason", "Nhập lý do từ 5 đến 500 ký tự.");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		Instant oldStart = event.getStartAt();
		Instant oldEnd = event.getEndAt();
		event.reschedule(request.startAt(), request.endAt(), request.registrationDeadline());
		event = eventRepository.saveAndFlush(event);

		ClubActivitySettings settings = guard.activitySettingsOf(clubId);
		Instant candidateDeadline = now.plus(Duration.ofHours(settings.rescheduleConfirmHours()));
		Instant reconfirmDeadline = candidateDeadline.isBefore(event.getStartAt()) ? candidateDeadline : event.getStartAt();

		List<EventRegistration> active = registrationRepository.findActiveByEventId(eventId);
		boolean hasConfirmed = false;
		for (EventRegistration reg : active) {
			if (!reg.getStatus().holdsSeat() || reg.isGuest()) {
				continue;
			}
			if (actorId.equals(reg.getAccountId())) {
				reg.reconfirm();
			}
			else {
				reg.requireReconfirmation(reconfirmDeadline);
				hasConfirmed = true;
			}
			registrationRepository.save(reg);
		}

		EventScheduleChange change = EventScheduleChange.record(
			eventId, oldStart, oldEnd, event.getStartAt(), event.getEndAt(),
			request.reason(), actorId, guard.fullNameOf(actorId), now, hasConfirmed ? reconfirmDeadline : null);
		scheduleChangeRepository.save(change);
		notices.rescheduled(event, change, active);
		return toDetail(event, actorId, now);
	}

	@Transactional
	public EventDetailResponse uploadCover(UUID clubId, UUID eventId, UUID actorId, MultipartFile file) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Instant now = Instant.now(clock);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.filter(e -> canViewEvent(e, actorId, now))
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-02")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.run");
		}
		if (event.effectiveStatus(now).isLocked()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (file == null) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.cover.missing");
		}
		String contentType = coverContentTypeOf(file);
		byte[] bytes = readBytes(file);
		if (!startsWith(bytes, contentType.equals("image/png") ? PNG_SIGNATURE : JPEG_SIGNATURE)) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.event.cover.type");
		}
		UUID fileId = fileStorage.store(FileCategory.EVENT_COVER, actorId, contentType, bytes);
		event.changeCover(fileId);
		event = eventRepository.saveAndFlush(event);
		return toDetail(event, actorId, now);
	}

	@Transactional(readOnly = true)
	public StoredFileContent downloadCover(UUID eventId, UUID viewerId) {
		Instant now = Instant.now(clock);
		Event event = eventRepository.findById(eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventStatus eff = event.effectiveStatus(now);
		boolean publiclyAccessible = event.isOpenToGuests()
			&& (eff == EventStatus.REGISTRATION_OPEN || eff == EventStatus.ONGOING);
		if (!publiclyAccessible) {
			boolean allowedViewer = viewerId != null
				&& (guard.isRosterMember(event.getClubId(), viewerId)
					|| guard.isEventStaff(eventId, viewerId)
					|| findCoHostBoardClub(eventId, viewerId) != null)
				&& canViewEvent(event, viewerId, now);
			if (!allowedViewer) {
				throw new BusinessException(ErrorCode.EVENT_NOT_FOUND);
			}
		}
		if (event.getCoverFileId() == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND);
		}
		return fileStorage.load(FileCategory.EVENT_COVER, event.getCoverFileId());
	}

	boolean canViewEvent(Event event, UUID viewerId, Instant now) {
		EventStatus eff = event.effectiveStatus(now);
		if (eff == EventStatus.DRAFT) {
			return event.getProposerId().equals(viewerId)
				|| (event.getRejectionReason() != null && guard.canApproveEvent(event.getClubId(), viewerId));
		}
		if (eff == EventStatus.PENDING_APPROVAL) {
			return event.getProposerId().equals(viewerId) || guard.canApproveEvent(event.getClubId(), viewerId);
		}
		return true;
	}

	EventDetailResponse toDetail(Event event, UUID viewerId, Instant now) {
		return toDetail(event, viewerId, now, null);
	}

	private EventDetailResponse toDetail(Event event, UUID viewerId, Instant now, CoHostClubRef viewingAsCoHost) {
		List<EventRegistration> active = registrationRepository.findActiveByEventId(event.getId());
		Set<UUID> peopleIds = new HashSet<>();
		peopleIds.add(event.getProposerId());
		if (event.getApproverId() != null) {
			peopleIds.add(event.getApproverId());
		}
		if (event.getLeadAccountId() != null) {
			peopleIds.add(event.getLeadAccountId());
		}
		Map<UUID, EventPersonRef> people = guard.personRefsOf(peopleIds);
		ClubActivitySettings settings = guard.activitySettingsOf(event.getClubId());
		EventSummaryResponse summary = toSummary(event, viewerId, active, people, settings, now);

		EventStatus eff = event.effectiveStatus(now);
		EventFundState fund = eventFunds.find(event.getId()).orElse(null);
		boolean viewsFund = fund != null
			&& (viewingAsCoHost != null ? eff.isStaffActive() : canViewFund(event, eff, viewerId));
		List<String> actions = viewingAsCoHost != null
			? coHostActions(eff, viewsFund)
			: computeAllowedActions(event, eff, viewerId, summary.myRegistration(), fund, now);
		ScheduleChangeResponse lastChange = scheduleChangeRepository
			.findTopByEventIdOrderByChangedAtDescIdDesc(event.getId())
			.map(ch -> new ScheduleChangeResponse(
				ch.getOldStartAt(), ch.getOldEndAt(), ch.getNewStartAt(), ch.getNewEndAt(),
				ch.getReason(), new EventPersonRef(ch.getActorId(), ch.getActorName()),
				ch.getChangedAt(), ch.getReconfirmDeadline()))
			.orElse(null);

		return new EventDetailResponse(
			summary.id(), summary.clubId(), summary.name(), summary.coverUrl(),
			summary.startAt(), summary.endAt(), summary.format(), summary.location(),
			summary.capacity(), summary.confirmedCount(), summary.waitlistCount(), summary.attendedCount(),
			summary.registrationDeadline(), summary.openToGuests(), summary.publicActivity(), summary.status(),
			summary.lead(), summary.myRegistration(), summary.actionRequired(),
			event.getDescription(), event.getOnlineUrl(),
			people.getOrDefault(event.getProposerId(), new EventPersonRef(event.getProposerId(), "")),
			event.getApproverId() == null ? null : people.get(event.getApproverId()),
			event.getRejectionReason(), event.getCancellationReason(),
			event.isStaffSignupOpen(), actions, event.getVersion(), event.getCreatedAt(),
			event.getStatusBeforeCancel() == null ? null : event.getStatusBeforeCancel().name(),
			fund == null ? null : fund.fundId(), viewsFund ? fund.status() : null,
			viewsFund ? Math.toIntExact(fund.openAdvances()) : null, lastChange, viewingAsCoHost);
	}

	boolean canViewReport(Event event, EventStatus status, UUID viewerId) {
		return guard.can(event, viewerId, "RPT-03") || isOnTeam(event, status, viewerId);
	}

	private boolean canViewFund(Event event, EventStatus status, UUID viewerId) {
		return guard.can(event, viewerId, "FIN-15") || isOnTeam(event, status, viewerId);
	}

	private boolean isOnTeam(Event event, EventStatus status, UUID viewerId) {
		return status.isStaffActive() && (guard.isEventLead(event, viewerId) || guard.isCurrentStaff(event, viewerId)
			|| findCoHostBoardClub(event.getId(), viewerId) != null);
	}

	private static List<String> coHostActions(EventStatus status, boolean viewsFund) {
		if (!status.isStaffActive()) {
			return List.of("VIEW_STAFF", "VIEW_REGISTRATIONS");
		}
		return viewsFund ? List.of("VIEW_STAFF", "VIEW_REGISTRATIONS", "VIEW_REPORT", "VIEW_FUND")
			: List.of("VIEW_STAFF", "VIEW_REGISTRATIONS", "VIEW_REPORT");
	}

	private void requireSettledFund(UUID eventId) {
		Optional<EventFundState> fund = eventFunds.find(eventId);
		long openAdvances = fund.map(EventFundState::openAdvances).orElse(0L);
		if (openAdvances > 0) {
			throw new BusinessException(ErrorCode.EVENT_HAS_OPEN_ADVANCES, String.valueOf(openAdvances));
		}
		if (fund.isEmpty() || !fund.get().settled()) {
			throw new BusinessException(ErrorCode.FUND_NOT_SETTLED);
		}
	}

	CoHostClubRef findCoHostBoardClub(UUID eventId, UUID viewerId) {
		for (EventCoHost ch : coHostRepository.findByEventIdAndStatus(eventId, EventCoHostStatus.ACCEPTED)) {
			if (guard.representsCoHost(ch.getCoHostClubId(), viewerId)) {
				return new CoHostClubRef(ch.getCoHostClubId(), ch.getCoHostClubName());
			}
		}
		return null;
	}

	MyEventRegistrationResponse toMyRegistration(
			Event event, EventRegistration reg, List<EventRegistration> activeRegs, ClubActivitySettings settings, Instant now) {
		Integer waitlistPos = null;
		if (reg.getStatus() == EventRegistrationStatus.WAITLISTED) {
			int pos = 0;
			for (EventRegistration r : activeRegs) {
				if (r.getStatus() == EventRegistrationStatus.WAITLISTED) {
					pos++;
					if (r.getId().equals(reg.getId())) {
						waitlistPos = pos;
						break;
					}
				}
			}
		}
		Instant cancelDeadline = cancelDeadlineOf(event, reg, settings);
		List<String> regActions = new ArrayList<>();
		EventStatus eff = event.effectiveStatus(now);
		if (!eff.isLocked() && now.isBefore(cancelDeadline)) {
			regActions.add("CANCEL");
		}
		if (!eff.isLocked() && now.isBefore(event.getStartAt())
				&& reg.getStatus() == EventRegistrationStatus.RECONFIRM_PENDING
				&& reg.getReconfirmDeadline() != null && now.isBefore(reg.getReconfirmDeadline())) {
			regActions.add("RECONFIRM");
		}
		return new MyEventRegistrationResponse(
			reg.getId(), reg.getStatus().name(), waitlistPos,
			reg.getRegisteredAt(), reg.getPromotedAt(), reg.getReconfirmDeadline(),
			cancelDeadline, List.copyOf(regActions));
	}

	static Instant cancelDeadlineOf(Event event, EventRegistration reg, ClubActivitySettings settings) {
		if (reg.getStatus() == EventRegistrationStatus.WAITLISTED) {
			return event.getStartAt();
		}
		if (reg.getStatus() == EventRegistrationStatus.RECONFIRM_PENDING && reg.getReconfirmDeadline() != null) {
			return reg.getReconfirmDeadline();
		}
		return event.getStartAt().minus(Duration.ofHours(settings.registrationCancelHours()));
	}

	List<StaffCandidateResponse> searchWorkingMembers(UUID clubId, String q) {
		List<MembershipView> working = guard.workingMembersOf(clubId);
		List<UUID> ids = working.stream().map(MembershipView::accountId).distinct().toList();
		Map<UUID, EventPersonRef> names = guard.personRefsOf(ids);
		String keyword = q == null ? "" : EventSearchText.normalize(q);
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		return ids.stream()
			.map(id -> names.getOrDefault(id, new EventPersonRef(id, "")))
			.filter(p -> keyword.isEmpty() || EventSearchText.normalize(p.fullName()).contains(keyword))
			.sorted(Comparator.comparing(EventPersonRef::fullName, collator))
			.map(p -> new StaffCandidateResponse(p.id(), p.fullName(), null))
			.toList();
	}

	private EventSummaryResponse toSummary(
			Event event,
			UUID viewerId,
			List<EventRegistration> activeRegs,
			Map<UUID, EventPersonRef> people,
			ClubActivitySettings settings,
			Instant now) {
		int confirmed = 0;
		int waitlist = 0;
		EventRegistration mine = null;
		for (EventRegistration reg : activeRegs) {
			if (reg.getStatus().holdsSeat()) {
				confirmed++;
			}
			else if (reg.getStatus() == EventRegistrationStatus.WAITLISTED) {
				waitlist++;
			}
			if (viewerId.equals(reg.getAccountId())) {
				mine = reg;
			}
		}

		MyEventRegistrationResponse myReg = mine == null ? null : toMyRegistration(event, mine, activeRegs, settings, now);
		EventStatus eff = event.effectiveStatus(now);
		boolean actionRequired = eff == EventStatus.PENDING_APPROVAL
			&& guard.canApproveEvent(event.getClubId(), viewerId);
		String coverUrl = event.getCoverFileId() == null
			? null
			: "/api/v1/public/events/" + event.getId() + "/cover?v=" + event.getCoverFileId();
		return new EventSummaryResponse(
			event.getId(), event.getClubId(), event.getName(), coverUrl,
			event.getStartAt(), event.getEndAt(), event.getFormat().name(), event.getLocation(),
			event.getCapacity(), confirmed, waitlist, 0, event.getRegistrationDeadline(),
			event.isOpenToGuests(), event.isPublicActivity(), eff.name(),
			event.getLeadAccountId() == null ? null : people.get(event.getLeadAccountId()),
			myReg, actionRequired);
	}

	private List<String> computeAllowedActions(
			Event event, EventStatus eff, UUID viewerId, MyEventRegistrationResponse myReg, EventFundState fund,
			Instant now) {
		List<String> actions = new ArrayList<>();
		boolean runs = guard.canRunEvent(event, viewerId);
		boolean lead = guard.can(event, viewerId, "EVT-11");
		if (eff == EventStatus.DRAFT && event.getProposerId().equals(viewerId)) {
			actions.add("SUBMIT");
		}
		if (eff == EventStatus.PENDING_APPROVAL && guard.canApproveEvent(event.getClubId(), viewerId)) {
			actions.add("APPROVE");
			actions.add("REJECT");
		}
		if (eff == EventStatus.APPROVED && runs) {
			actions.add("OPEN_REGISTRATION");
		}
		if ((eff == EventStatus.APPROVED || eff == EventStatus.REGISTRATION_OPEN) && runs) {
			actions.add("RESCHEDULE");
		}
		if (eff.isCancellable() && guard.can(event, viewerId, "EVT-03")) {
			actions.add("CANCEL");
		}
		if (eff == EventStatus.ENDED && guard.can(event, viewerId, "EVT-09")
				&& fund != null && fund.settled() && fund.openAdvances() == 0) {
			actions.add("CLOSE");
		}
		if (eff.isStaffActive() && (guard.can(event, viewerId, "EVT-06") || guard.canManageEventStaff(event, viewerId))) {
			actions.add("MANAGE_SUBCOMMITTEES");
		}
		if (!eff.isLocked() && guard.can(event, viewerId, "EVT-02")) {
			actions.add("CHANGE_COVER");
		}
		if (eff.isStaffActive() && lead) {
			actions.add("DECIDE_STAFF_REQUESTS");
		}
		if (event.isRegistrationOpen(now) && guard.isActiveMember(event.getClubId(), viewerId) && myReg == null) {
			actions.add("REGISTER");
		}
		if (guard.isOrganizer(event, viewerId)) {
			actions.add("VIEW_STAFF");
			actions.add("VIEW_REGISTRATIONS");
		}
		if (canViewReport(event, eff, viewerId)) {
			actions.add("VIEW_REPORT");
		}
		if (fund != null && canViewFund(event, eff, viewerId)) {
			actions.add("VIEW_FUND");
		}
		if (eff.hasAttendance() && guard.managesAttendance(event, viewerId)) {
			actions.add("VIEW_ATTENDANCE");
		}
		return List.copyOf(actions);
	}

	private static void requireReason(String reason) {
		if (reason == null || reason.length() < REASON_MIN || reason.length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("reason", "Nhập lý do từ 5 đến 500 ký tự.");
		}
	}

	private static EventFormat parseFormat(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return EventFormat.valueOf(raw);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static String coverContentTypeOf(MultipartFile file) {
		String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
		String expected = null;
		if (name.endsWith(".png")) {
			expected = "image/png";
		}
		else if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
			expected = "image/jpeg";
		}
		String declared = file.getContentType();
		if (expected == null || (declared != null && !declared.isEmpty() && !declared.equals(expected))) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.event.cover.type");
		}
		if (file.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.event.cover.empty");
		}
		if (file.getSize() > MAX_COVER_BYTES) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.event.cover.tooLarge");
		}
		return expected;
	}

	private static byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static boolean startsWith(byte[] content, byte[] signature) {
		return content.length >= signature.length
			&& Arrays.equals(content, 0, signature.length, signature, 0, signature.length);
	}

}
