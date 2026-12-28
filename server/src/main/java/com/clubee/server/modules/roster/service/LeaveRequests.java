package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.roster.dto.DepartmentRefResponse;
import com.clubee.server.modules.roster.dto.LeaveRequestResponse;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class LeaveRequests {

	private static final List<String> DECISIONS = List.of("APPROVE", "REJECT");

	private final LeaveRequestRepository requests;

	private final LeaveRules rules;

	private final DepartmentQuery departments;

	private final RosterPeople people;

	private final Clock clock;

	Optional<LeaveRequest> latestOf(UUID membershipId) {
		return requests.findFirstByMembershipIdOrderByCreatedAtDescIdDesc(membershipId);
	}

	void closePending(UUID membershipId, LeaveRequestStatus status, UUID actorId, String note) {
		requests.findByMembershipIdAndStatus(membershipId, LeaveRequestStatus.PENDING).ifPresent(request -> {
			request.close(status, actorId, Instant.now(clock), note);
			requests.saveAndFlush(request);
		});
	}

	LeaveRequestResponse toResponse(LeaveRequest request, MembershipRecord member, UUID viewerId, boolean decides) {
		return toResponses(request.getClubId(), List.of(request), Map.of(member.id(), member), viewerId, decides)
			.getFirst();
	}

	List<LeaveRequestResponse> toResponses(UUID clubId, List<LeaveRequest> rows, Map<UUID, MembershipRecord> members,
		UUID viewerId, boolean decides) {
		if (rows.isEmpty()) {
			return List.of();
		}
		Map<UUID, ClubDepartment> byId = departments.findAll(clubId).stream()
			.collect(Collectors.toMap(ClubDepartment::id, Function.identity()));
		Map<UUID, PersonRefResponse> names = people.of(rows.stream()
			.flatMap(request -> Stream.of(request.getAccountId(), request.getDecidedBy()))
			.filter(Objects::nonNull)
			.toList());
		return rows.stream().map(request -> {
			MembershipRecord member = members.get(request.getMembershipId());
			ClubDepartment department = member == null || member.mainDepartmentId() == null ? null
				: byId.get(member.mainDepartmentId());
			boolean open = decides && request.isPending() && !request.getAccountId().equals(viewerId);
			return new LeaveRequestResponse(request.getId(), request.getMembershipId(),
				names.get(request.getAccountId()),
				department == null ? null : new DepartmentRefResponse(department.id(), department.name()),
				request.getReason(), request.getStatus(), request.getCreatedAt(),
				request.getDecidedBy() == null ? null : names.get(request.getDecidedBy()), request.getDecidedAt(),
				request.getDecisionNote(),
				request.isPending() && member != null && member.status() != MemberStatus.LEFT ? rules.blockersOf(member)
					: List.of(),
				open ? DECISIONS : List.of(), request.getVersion(), open);
		}).toList();
	}

}
