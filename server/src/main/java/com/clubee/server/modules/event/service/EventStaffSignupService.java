package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.RejectStaffSignupRequest;
import com.clubee.server.modules.event.dto.StaffSignupInfoResponse;
import com.clubee.server.modules.event.dto.StaffSignupOptionResponse;
import com.clubee.server.modules.event.dto.StaffSignupRequestDto;
import com.clubee.server.modules.event.dto.StaffSignupRequestRowResponse;
import com.clubee.server.modules.event.dto.StaffSignupSettingRequest;
import com.clubee.server.modules.event.dto.StaffSignupSettingResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.entity.StaffSignupRequest;
import com.clubee.server.modules.event.entity.StaffSignupStatus;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.StaffSignupRequestRepository;
import com.clubee.server.modules.org.api.MemberDepartments;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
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
public class EventStaffSignupService {
	private final ClubMutationLock locks;

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final EventRepository eventRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final EventStaffRepository staffRepository;

	private final StaffSignupRequestRepository requestRepository;

	private final EventGuard guard;

	private final EventNotices notices;

	private final ScheduleConflicts conflicts;

	private final MemberDepartments departments;

	private final Clock clock;

	@Transactional(readOnly = true)
	public StaffSignupInfoResponse getInfo(UUID clubId, UUID eventId, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		return buildInfo(event, viewerId, Instant.now(clock));
	}

	@Transactional
	public StaffSignupSettingResponse setOpen(
			UUID clubId, UUID eventId, UUID actorId, StaffSignupSettingRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.canManageEventStaff(event, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		EventGuard.requireVersion(request.version(), event.getVersion());
		if (!event.effectiveStatus(Instant.now(clock)).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (request.open() == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("open", "Chọn mở hoặc đóng đăng ký.");
		}
		if (event.isStaffSignupOpen() != request.open()) {
			event.setStaffSignupOpen(request.open());
			event = eventRepository.saveAndFlush(event);
		}
		return new StaffSignupSettingResponse(event.isStaffSignupOpen(), event.getVersion());
	}

	@Transactional
	public StaffSignupInfoResponse signUp(UUID clubId, UUID eventId, UUID actorId, StaffSignupRequestDto request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.isActiveMember(clubId, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.register");
		}
		Instant now = Instant.now(clock);
		if (!event.isStaffSignupOpen() || !event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.SIGNUP_CLOSED);
		}
		UUID subId = request == null ? null : request.subcommitteeId();
		EventSubcommittee sub = subId == null ? null
			: subcommitteeRepository.findByIdAndEventId(subId, eventId).orElse(null);
		if (sub == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("subcommitteeId", "Chọn tiểu ban.");
		}
		if (staffRepository.findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(sub.getId(), actorId).isPresent()) {
			throw new BusinessException(ErrorCode.ALREADY_STAFF);
		}
		if (requestRepository.findBySubcommitteeIdAndAccountIdAndStatus(sub.getId(), actorId, StaffSignupStatus.PENDING).isPresent()) {
			throw new BusinessException(ErrorCode.REQUEST_PENDING);
		}

		long count = staffRepository.countBySubcommitteeIdAndLeftAtIsNull(sub.getId());
		boolean full = sub.getQuota() != null && count >= sub.getQuota();
		if (!full) {
			staffRepository.save(EventStaff.join(eventId, sub.getId(), actorId, EventStaffKind.MEMBER, false, now));
			notices.signedUp(event, sub, actorId);
		}
		else {
			String note = request.note();
			if (note.length() < REASON_MIN || note.length() > REASON_MAX) {
				throw new BusinessException(ErrorCode.VALIDATION)
					.withDetail("error.event.validation")
					.withFieldError("note", "Tiểu ban đã đủ chỉ tiêu: nhập lời nhắn từ 5 đến 500 ký tự gửi Trưởng BTC.");
			}
			requestRepository.save(StaffSignupRequest.create(eventId, sub.getId(), actorId, note));
			notices.signupOverQuota(event, sub, note, actorId);
		}
		return buildInfo(event, actorId, now);
	}

	@Transactional(readOnly = true)
	public List<StaffSignupRequestRowResponse> listRequests(UUID clubId, UUID eventId, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.can(event, viewerId, "EVT-11")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.lead");
		}
		List<StaffSignupRequest> pending = requestRepository
			.findByEventIdAndStatusOrderByCreatedAtAscIdAsc(eventId, StaffSignupStatus.PENDING);
		Map<UUID, EventSubcommittee> subById = subMapOf(eventId);
		Map<UUID, Integer> counts = countBySubOf(eventId);
		Map<UUID, EventPersonRef> people = peopleOf(pending);
		Map<UUID, String> departmentNames = departmentNamesOf(clubId, pending);
		return pending.stream().map(r -> toRow(r, subById, counts, people, departmentNames)).toList();
	}

	@Transactional
	public StaffSignupRequestRowResponse approve(UUID clubId, UUID eventId, UUID requestId, UUID actorId) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		StaffSignupRequest req = requestRepository.findByIdAndEventId(requestId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-11")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.lead");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (req.getStatus() != StaffSignupStatus.PENDING) {
			throw new BusinessException(ErrorCode.REQUEST_DECIDED);
		}
		if (staffRepository.findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(req.getSubcommitteeId(), req.getAccountId()).isPresent()) {
			throw new BusinessException(ErrorCode.ALREADY_STAFF);
		}
		if (!guard.isActiveMember(clubId, req.getAccountId())) {
			throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
		}
		req.approve(actorId, now);
		requestRepository.save(req);
		staffRepository.save(EventStaff.join(
			eventId, req.getSubcommitteeId(), req.getAccountId(), EventStaffKind.MEMBER, true, now));
		StaffSignupRequestRowResponse row = toRow(
			req, subMapOf(eventId), countBySubOf(eventId), peopleOf(List.of(req)), departmentNamesOf(clubId, List.of(req)));
		notices.signupApproved(event, req, row.subcommitteeName(), actorId);
		return row;
	}

	@Transactional
	public StaffSignupRequestRowResponse reject(
			UUID clubId, UUID eventId, UUID requestId, UUID actorId, RejectStaffSignupRequest body) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		StaffSignupRequest req = requestRepository.findByIdAndEventId(requestId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-11")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.lead");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (req.getStatus() != StaffSignupStatus.PENDING) {
			throw new BusinessException(ErrorCode.REQUEST_DECIDED);
		}
		String reason = body == null ? "" : body.reason();
		if (reason.length() < REASON_MIN || reason.length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("reason", "Nhập lý do từ 5 đến 500 ký tự.");
		}
		req.reject(actorId, now, reason);
		requestRepository.save(req);
		StaffSignupRequestRowResponse row = toRow(
			req, subMapOf(eventId), countBySubOf(eventId), peopleOf(List.of(req)), departmentNamesOf(clubId, List.of(req)));
		notices.signupRejected(event, req, row.subcommitteeName(), actorId);
		return row;
	}

	private StaffSignupInfoResponse buildInfo(Event event, UUID viewerId, Instant now) {
		List<EventSubcommittee> subs = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(event.getId());
		Map<UUID, EventSubcommittee> subById = new HashMap<>();
		for (EventSubcommittee s : subs) {
			subById.put(s.getId(), s);
		}
		List<EventStaff> activeStaff = staffRepository.findByEventIdAndLeftAtIsNull(event.getId());
		Map<UUID, Integer> countBySub = new HashMap<>();
		List<String> mySubNames = new java.util.ArrayList<>();
		for (EventStaff staff : activeStaff) {
			countBySub.merge(staff.getSubcommitteeId(), 1, Integer::sum);
			if (staff.getAccountId().equals(viewerId)) {
				EventSubcommittee sub = subById.get(staff.getSubcommitteeId());
				if (sub != null) {
					mySubNames.add(sub.getName());
				}
			}
		}
		String mySubName = mySubNames.isEmpty() ? null : String.join(", ", mySubNames);
		List<StaffSignupOptionResponse> options = subs.stream()
			.map(s -> {
				int count = countBySub.getOrDefault(s.getId(), 0);
				boolean full = s.getQuota() != null && count >= s.getQuota();
				return new StaffSignupOptionResponse(s.getId(), s.getName(), s.getDescription(), s.getQuota(), count, full);
			})
			.toList();
		List<StaffSignupRequest> myPendingList = requestRepository
			.findByEventIdAndAccountIdAndStatus(event.getId(), viewerId, StaffSignupStatus.PENDING);
		StaffSignupRequestRowResponse myPending = myPendingList.stream()
			.findFirst()
			.map(r -> toRow(r, subById, countBySub, peopleOf(List.of(r)),
				departmentNamesOf(event.getClubId(), List.of(r))))
			.orElse(null);
		Set<UUID> blockedSubIds = new HashSet<>();
		for (EventStaff staff : activeStaff) {
			if (staff.getAccountId().equals(viewerId)) {
				blockedSubIds.add(staff.getSubcommitteeId());
			}
		}
		for (StaffSignupRequest req : myPendingList) {
			blockedSubIds.add(req.getSubcommitteeId());
		}
		boolean accepting = event.isStaffSignupOpen() && event.effectiveStatus(now).isStaffActive();
		boolean hasOpenSub = subs.stream().anyMatch(s -> !blockedSubIds.contains(s.getId()));
		boolean canSignUp = accepting && hasOpenSub && guard.isActiveMember(event.getClubId(), viewerId);
		return new StaffSignupInfoResponse(event.isStaffSignupOpen(), mySubName, myPending, canSignUp,
			conflicts.with(event, Set.of(viewerId)).getOrDefault(viewerId, List.of()), options);
	}

	private Map<UUID, EventSubcommittee> subMapOf(UUID eventId) {
		Map<UUID, EventSubcommittee> map = new HashMap<>();
		for (EventSubcommittee sub : subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId)) {
			map.put(sub.getId(), sub);
		}
		return map;
	}

	private Map<UUID, Integer> countBySubOf(UUID eventId) {
		Map<UUID, Integer> map = new HashMap<>();
		for (EventStaff s : staffRepository.findByEventIdAndLeftAtIsNull(eventId)) {
			map.merge(s.getSubcommitteeId(), 1, Integer::sum);
		}
		return map;
	}

	private Map<UUID, EventPersonRef> peopleOf(List<StaffSignupRequest> requests) {
		Set<UUID> ids = new HashSet<>();
		for (StaffSignupRequest r : requests) {
			ids.add(r.getAccountId());
			if (r.getDecidedBy() != null) {
				ids.add(r.getDecidedBy());
			}
		}
		return guard.personRefsOf(ids);
	}

	private Map<UUID, String> departmentNamesOf(UUID clubId, List<StaffSignupRequest> requests) {
		return departments.namesOf(clubId, requests.stream().map(StaffSignupRequest::getAccountId).toList());
	}

	private static StaffSignupRequestRowResponse toRow(
			StaffSignupRequest r,
			Map<UUID, EventSubcommittee> subById,
			Map<UUID, Integer> counts,
			Map<UUID, EventPersonRef> people,
			Map<UUID, String> departmentNames) {
		EventSubcommittee sub = subById.get(r.getSubcommitteeId());
		return new StaffSignupRequestRowResponse(
			r.getId(),
			r.getSubcommitteeId(),
			sub == null ? "" : sub.getName(),
			people.getOrDefault(r.getAccountId(), new EventPersonRef(r.getAccountId(), "")),
			departmentNames.get(r.getAccountId()),
			counts.getOrDefault(r.getSubcommitteeId(), 0),
			sub == null ? null : sub.getQuota(),
			r.getNote(),
			r.getStatus().name(),
			r.getCreatedAt(),
			r.getDecidedBy() == null ? null : people.get(r.getDecidedBy()),
			r.getDecidedAt(),
			r.getReason());
	}

}
