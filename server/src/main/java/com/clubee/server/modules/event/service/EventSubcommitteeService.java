package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.event.dto.AddCollaboratorRequest;
import com.clubee.server.modules.event.dto.AddSubcommitteeMemberRequest;
import com.clubee.server.modules.event.dto.CreateSubcommitteeRequest;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.InviteCandidateResponse;
import com.clubee.server.modules.event.dto.SetSubcommitteeLeadRequest;
import com.clubee.server.modules.event.dto.SubcommitteeMemberResponse;
import com.clubee.server.modules.event.dto.SubcommitteeResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.org.api.MemberDepartments;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventSubcommitteeService {

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final EventRepository eventRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final EventStaffRepository staffRepository;

	private final EventCoHostRepository coHostRepository;

	private final EventCandidateService candidates;

	private final MemberDepartments departments;

	private final EventGuard guard;

	private final EventNotices notices;

	private final Clock clock;
	private final EventStaffEligibility eligibility;
	private final ClubMutationLock locks;
	private final com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;

	@Transactional(readOnly = true)
	public List<SubcommitteeResponse> list(UUID clubId, UUID eventId, UUID viewerId) {
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.EVENT_NOT_FOUND);
			});
		boolean coHostBoard = isCoHostBoardViewer(event, viewerId);
		if (!coHostBoard && !guard.isRosterMember(clubId, viewerId) && !guard.isEventStaff(event, viewerId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		if (!coHostBoard && !guard.isOrganizer(event, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		List<EventSubcommittee> subs = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId);
		List<EventStaff> allStaff = staffRepository.findByEventIdAndLeftAtIsNull(eventId);
		Map<UUID, List<EventStaff>> staffBySub = new HashMap<>();
		Set<UUID> peopleIds = new HashSet<>();
		for (EventStaff staff : allStaff) {
			staffBySub.computeIfAbsent(staff.getSubcommitteeId(), k -> new ArrayList<>()).add(staff);
			peopleIds.add(staff.getAccountId());
		}
		Map<UUID, EventPersonRef> people = guard.personRefsOf(peopleIds);
		Instant now = Instant.now(clock);
		Map<UUID, String> departmentNames = departmentNamesOf(event.getClubId(), allStaff);
		return subs.stream()
			.map(sub -> toResponse(event, sub, staffBySub.getOrDefault(sub.getId(), List.of()), people,
				departmentNames, viewerId, now))
			.toList();
	}

	@Transactional
	public SubcommitteeResponse create(UUID clubId, UUID eventId, UUID actorId, CreateSubcommitteeRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-06")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		List<EventSubcommittee> existingSubs = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId);
		Map<String, String> errors = new LinkedHashMap<>();
		if (request.name().length() < 2 || request.name().length() > 120) {
			errors.put("name", "Tên tiểu ban từ 2 đến 120 ký tự.");
		}
		else if (existingSubs.stream().anyMatch(s -> s.getName().equalsIgnoreCase(request.name()))) {
			errors.put("name", "Tên tiểu ban đã tồn tại trong sự kiện.");
		}
		if (request.description().length() > 1000) {
			errors.put("description", "Mô tả tối đa 1000 ký tự.");
		}
		if (request.quota() != null && (request.quota() < 1 || request.quota() > 9999)) {
			errors.put("quota", "Chỉ tiêu phải là số nguyên dương.");
		}
		UUID leadId = request.leadUserId();
		if (leadId != null) {
			if (!guard.isActiveMember(clubId, leadId)) {
				errors.put("leadUserId", "Trưởng tiểu ban phải là thành viên Thử việc hoặc Chính thức.");
			}
			else if (existingSubs.stream().anyMatch(s -> leadId.equals(s.getLeadAccountId()))) {
				throw new BusinessException(ErrorCode.LEAD_TAKEN);
			}
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}
		EventSubcommittee sub = EventSubcommittee.create(eventId, clubId, request.name(), request.description(), request.quota());
		if (leadId != null) {
			sub.assignLead(leadId);
		}
		EventSubcommittee saved = subcommitteeRepository.save(sub);
		List<EventStaff> members = List.of();
		Map<UUID, EventPersonRef> people = Map.of();
		if (leadId != null) {
			if (staffRepository.findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(saved.getId(), leadId).isEmpty()) {
				staffRepository.save(EventStaff.join(eventId, saved.getId(), leadId, EventStaffKind.MEMBER, false, now));
			}
			members = staffRepository.findBySubcommitteeIdAndLeftAtIsNull(saved.getId());
			people = guard.personRefsOf(List.of(leadId));
			positionRecorder.grant(clubId, actorId, leadId, com.clubee.server.modules.org.api.PositionRole.SUBCOMMITTEE_LEAD,
				eventId, saved.getId(), clubId, "Phân công trưởng tiểu ban");
			notices.subcommitteeLeadChosen(event, saved, null, null, actorId);
		}
		return toResponse(event, saved, members, people, departmentNamesOf(clubId, members), actorId, now);
	}

	@Transactional(readOnly = true)
	public List<InviteCandidateResponse> listStaffCandidates(UUID clubId, UUID eventId, UUID viewerId, String q, UUID coHostId) {
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		requireInside(event, viewerId);
		if (coHostId != null) {
			if (!guard.canManageEventStaff(event, viewerId)) {
				throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
			}
			EventCoHost coHost = coHostRepository.findByIdAndEventIdAndHostClubId(coHostId, eventId, clubId)
				.orElseThrow(() -> new BusinessException(ErrorCode.CO_HOST_NOT_FOUND));
			if (coHost.getStatus() != EventCoHostStatus.ACCEPTED) {
				throw new BusinessException(ErrorCode.CO_HOST_NOT_ACTIVE);
			}
			return candidates.inviteCandidates(event, coHost.getCoHostClubId(), q).stream()
				.filter(person -> !guard.hasCurrentMembership(clubId, person.id())).toList();
		}
		boolean leadsAnySub = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId).stream()
			.anyMatch(s -> guard.canScope(clubId, viewerId, "EVT-07", "SUBCOMMITTEE", s.getId()));
		if (!guard.canManageEventStaff(event, viewerId) && !leadsAnySub) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		return candidates.inviteCandidates(event, clubId, q);
	}

	@Transactional
	public SubcommitteeResponse addMember(
			UUID clubId, UUID eventId, UUID subcommitteeId, UUID actorId, AddSubcommitteeMemberRequest request) {
		locks.acquireAll(clubsTouchedBy(clubId, request));
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		requireInside(event, actorId);
		EventSubcommittee sub = subcommitteeRepository.findByIdAndEventId(subcommitteeId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SUBCOMMITTEE_NOT_FOUND));
		UUID coHostId = request == null ? null : request.coHostId();
		if (coHostId != null) {
			if (!guard.canManageEventStaff(event, actorId)) {
				throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
			}
		}
		else if (!guard.canInviteToSubcommittee(event, sub, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		UUID targetId = request == null ? null : request.userId();
		if (targetId == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("userId", "Chọn người cần thêm.");
		}
		if (coHostId != null) {
			EventCoHost coHost = coHostRepository.findByIdAndEventIdAndHostClubId(coHostId, eventId, clubId)
				.orElseThrow(() -> new BusinessException(ErrorCode.CO_HOST_NOT_FOUND));
			if (coHost.getStatus() != EventCoHostStatus.ACCEPTED) {
				throw new BusinessException(ErrorCode.CO_HOST_NOT_ACTIVE);
			}
			if (guard.hasCurrentMembership(clubId, targetId) || !guard.isActiveMember(coHost.getCoHostClubId(), targetId)) {
				throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
			}
			return saveStaffAndBuildResponse(
				event, sub, targetId, EventStaffKind.CO_HOST, coHost.getCoHostClubId(), actorId, now);
		}
		if (!guard.isActiveMember(clubId, targetId)) {
			throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
		}
		return saveStaffAndBuildResponse(event, sub, targetId, EventStaffKind.MEMBER, null, actorId, now);
	}

	@Transactional
	public SubcommitteeResponse addCollaborator(
			UUID clubId, UUID eventId, UUID subcommitteeId, UUID actorId, AddCollaboratorRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventSubcommittee sub = subcommitteeRepository.findByIdAndEventId(subcommitteeId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SUBCOMMITTEE_NOT_FOUND));
		if (!guard.canManageEventStaff(event, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		String email = request == null ? "" : request.email();
		if (email.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("email", "Nhập email tài khoản cộng tác viên.");
		}
		UUID targetId = guard.findActiveUserIdByEmail(email)
			.orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
		if (guard.hasCurrentMembership(clubId, targetId)) {
			throw new BusinessException(ErrorCode.IS_MEMBER);
		}
		return saveStaffAndBuildResponse(event, sub, targetId, EventStaffKind.COLLABORATOR, null, actorId, now);
	}

	@Transactional
	public SubcommitteeResponse setLead(
			UUID clubId, UUID eventId, UUID subcommitteeId, UUID actorId, SetSubcommitteeLeadRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventSubcommittee sub = subcommitteeRepository.findByIdAndEventId(subcommitteeId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SUBCOMMITTEE_NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-06")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		UUID targetId = request == null ? null : request.userId();
		if (targetId == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("userId", "Chọn trưởng tiểu ban.");
		}
		List<EventStaff> members = staffRepository.findBySubcommitteeIdAndLeftAtIsNull(subcommitteeId);
		EventStaff targetStaff = members.stream()
			.filter(m -> m.getAccountId().equals(targetId))
			.findFirst()
			.orElse(null);
		if (targetStaff == null) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("userId", "Chọn trong nhân sự hiện có của tiểu ban.");
		}
		if (!eligibility.canLead(clubId, eventId, targetStaff)) {
			throw new BusinessException(ErrorCode.LEAD_NOT_ELIGIBLE);
		}
		boolean leadsOther = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId).stream()
			.anyMatch(other -> !other.getId().equals(subcommitteeId) && targetId.equals(other.getLeadAccountId()));
		if (leadsOther) {
			throw new BusinessException(ErrorCode.LEAD_TAKEN);
		}
		UUID previousLeadId = sub.getLeadAccountId();
		if (targetId.equals(previousLeadId)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("userId", "Người này đang là trưởng tiểu ban.");
		}
		String reason = request.reason();
		if (previousLeadId != null && (reason.length() < REASON_MIN || reason.length() > REASON_MAX)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("reason", "Nhập lý do đổi trưởng tiểu ban từ 5 đến 500 ký tự.");
		}
		sub.assignLead(targetId);
		subcommitteeRepository.save(sub);
		UUID sourceClub = targetStaff.getSourceClubId() == null ? clubId : targetStaff.getSourceClubId();
		positionRecorder.grant(clubId, actorId, targetId, com.clubee.server.modules.org.api.PositionRole.SUBCOMMITTEE_LEAD,
			eventId, subcommitteeId, sourceClub, reason.isBlank() ? "Phân công trưởng tiểu ban" : reason);
		notices.subcommitteeLeadChosen(event, sub, previousLeadId, reason, actorId);
		Map<UUID, EventPersonRef> people = guard.personRefsOf(
			members.stream().map(EventStaff::getAccountId).collect(Collectors.toSet()));
		return toResponse(event, sub, members, people, departmentNamesOf(event.getClubId(), members), actorId, now);
	}

	private SubcommitteeResponse saveStaffAndBuildResponse(
			Event event, EventSubcommittee sub, UUID targetId, EventStaffKind kind, UUID sourceClubId, UUID actorId, Instant now) {
		if (staffRepository.findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(sub.getId(), targetId).isPresent()) {
			throw new BusinessException(ErrorCode.ALREADY_STAFF);
		}
		long currentCount = staffRepository.countBySubcommitteeIdAndLeftAtIsNull(sub.getId());
		boolean overQuota = sub.getQuota() != null && currentCount >= sub.getQuota();
		EventStaff created = kind == EventStaffKind.CO_HOST
			? EventStaff.joinCoHost(event.getId(), sub.getId(), targetId, sourceClubId, overQuota, now)
			: EventStaff.join(event.getId(), sub.getId(), targetId, kind, overQuota, now);
		staffRepository.save(created);
		notices.staffAdded(event, sub, targetId, kind, actorId);
		List<EventStaff> members = staffRepository.findBySubcommitteeIdAndLeftAtIsNull(sub.getId());
		Map<UUID, EventPersonRef> people = guard.personRefsOf(
			members.stream().map(EventStaff::getAccountId).collect(Collectors.toSet()));
		return toResponse(event, sub, members, people, departmentNamesOf(event.getClubId(), members), actorId, now);
	}

	private boolean isCoHostBoardViewer(Event event, UUID viewerId) {
		if (!event.getStatus().isStaffActive()) {
			return false;
		}
		for (EventCoHost ch : coHostRepository.findByEventIdAndStatus(event.getId(), EventCoHostStatus.ACCEPTED)) {
			if (guard.representsCoHost(ch.getCoHostClubId(), viewerId)) {
				return true;
			}
		}
		return false;
	}

	private UUID findAcceptedCoHostClubForMember(UUID eventId, UUID accountId) {
		for (EventCoHost ch : coHostRepository.findByEventIdAndStatus(eventId, EventCoHostStatus.ACCEPTED)) {
			if (guard.isActiveMember(ch.getCoHostClubId(), accountId)) {
				return ch.getCoHostClubId();
			}
		}
		return null;
	}

	private boolean isAcceptedCoHostClub(UUID eventId, UUID coHostClubId) {
		return coHostRepository.findByEventIdAndStatus(eventId, EventCoHostStatus.ACCEPTED).stream()
			.anyMatch(ch -> ch.getCoHostClubId().equals(coHostClubId));
	}

	private SubcommitteeResponse toResponse(
			Event event,
			EventSubcommittee sub,
			List<EventStaff> staffList,
			Map<UUID, EventPersonRef> people,
			Map<UUID, String> departmentNames,
			UUID viewerId,
			Instant now) {
		List<EventCoHost> allCoHosts = coHostRepository.findByEventIdOrderByInvitedAtDescIdDesc(event.getId());
		Map<UUID, String> coHostNames = new HashMap<>();
		boolean hasAcceptedCoHost = false;
		for (EventCoHost ch : allCoHosts) {
			coHostNames.putIfAbsent(ch.getCoHostClubId(), ch.getCoHostClubName());
			if (ch.getStatus() == EventCoHostStatus.ACCEPTED) {
				hasAcceptedCoHost = true;
			}
		}
		List<SubcommitteeMemberResponse> mapped = staffList.stream()
			.map(s -> new SubcommitteeMemberResponse(
				s.getAccountId(),
				people.getOrDefault(s.getAccountId(), new EventPersonRef(s.getAccountId(), "")).fullName(),
				departmentNames.get(s.getAccountId()),
				s.getKind().name(),
				s.getKind() == EventStaffKind.CO_HOST && s.getSourceClubId() != null
					? coHostNames.get(s.getSourceClubId())
					: null,
				s.isOverQuota()))
			.toList();

		SubcommitteeMemberResponse lead = sub.getLeadAccountId() == null
			? null
			: mapped.stream().filter(m -> m.id().equals(sub.getLeadAccountId())).findFirst().orElse(null);
		List<SubcommitteeMemberResponse> members = mapped.stream()
			.filter(m -> lead == null || !m.id().equals(lead.id()))
			.toList();

		boolean active = event.effectiveStatus(now).isStaffActive();
		List<String> actions = new ArrayList<>();
		if (active && guard.canInviteToSubcommittee(event, sub, viewerId)) {
			actions.add("INVITE_MEMBER");
		}
		if (active && guard.canManageEventStaff(event, viewerId)) {
			actions.add("ADD_COLLABORATOR");
			if (hasAcceptedCoHost) {
				actions.add("ADD_CO_HOST_STAFF");
			}
		}
		if (active && guard.can(event, viewerId, "EVT-06")) actions.add("SET_LEAD");
		return new SubcommitteeResponse(
			sub.getId(), sub.getName(), sub.getDescription(), sub.getQuota(), lead, members, List.copyOf(actions));
	}

	private Map<UUID, String> departmentNamesOf(UUID hostClubId, List<EventStaff> staffList) {
		Map<UUID, Set<UUID>> accountsByClub = staffList.stream()
			.collect(Collectors.groupingBy(
				staff -> staff.getSourceClubId() == null ? hostClubId : staff.getSourceClubId(),
				Collectors.mapping(EventStaff::getAccountId, Collectors.toSet())));
		Map<UUID, String> names = new HashMap<>();
		accountsByClub.forEach((clubId, accountIds) -> names.putAll(departments.namesOf(clubId, accountIds)));
		return names;
	}

	private void requireInside(Event event, UUID accountId) {
		if (!guard.isRosterMember(event.getClubId(), accountId) && !guard.isEventStaff(event, accountId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
	}

	private Set<UUID> clubsTouchedBy(UUID clubId, AddSubcommitteeMemberRequest request) {
		Set<UUID> clubs = new HashSet<>(Set.of(clubId));
		if (request != null && request.coHostId() != null) {
			coHostRepository.findCoHostClubId(request.coHostId()).ifPresent(clubs::add);
		}
		return clubs;
	}

}
