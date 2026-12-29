package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.InviteCandidateResponse;
import com.clubee.server.modules.event.dto.ScheduleConflictResponse;
import com.clubee.server.modules.event.dto.StaffCandidateResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventSearchText;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.MemberDepartments;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventCandidateService {

	private final EventGuard guard;

	private final MemberDepartments departments;

	private final ScheduleConflicts conflicts;

	@Transactional(readOnly = true)
	public List<StaffCandidateResponse> listLeadCandidates(UUID clubId, UUID viewerId, String q) {
		guard.requireRosterMember(clubId, viewerId);
		if (!guard.canCreateEvent(clubId, viewerId) && !guard.canApproveEvent(clubId, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.create");
		}
		return workingMembers(clubId, q);
	}

	List<InviteCandidateResponse> inviteCandidates(Event event, UUID clubId, String q) {
		List<StaffCandidateResponse> people = workingMembers(clubId, q);
		Map<UUID, List<ScheduleConflictResponse>> busy = conflicts.with(event,
			people.stream().map(StaffCandidateResponse::id).collect(Collectors.toSet()));
		return people.stream()
			.map(person -> new InviteCandidateResponse(person.id(), person.fullName(), person.departmentName(),
				busy.getOrDefault(person.id(), List.of())))
			.toList();
	}

	private List<StaffCandidateResponse> workingMembers(UUID clubId, String q) {
		List<UUID> ids = guard.workingMembersOf(clubId).stream().map(MembershipView::accountId).distinct().toList();
		Map<UUID, EventPersonRef> names = guard.personRefsOf(ids);
		Map<UUID, String> departmentNames = departments.namesOf(clubId, ids);
		String keyword = q == null ? "" : EventSearchText.normalize(q);
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		return ids.stream()
			.map(id -> names.getOrDefault(id, new EventPersonRef(id, "")))
			.filter(person -> keyword.isEmpty() || EventSearchText.normalize(person.fullName()).contains(keyword))
			.sorted(Comparator.comparing(EventPersonRef::fullName, collator))
			.map(person -> new StaffCandidateResponse(person.id(), person.fullName(), departmentNames.get(person.id())))
			.toList();
	}

}
