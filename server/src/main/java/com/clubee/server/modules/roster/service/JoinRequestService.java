package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.AccountProfileQuery;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.club.api.ClubMembershipPolicyQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.dto.CreateJoinRequest;
import com.clubee.server.modules.roster.dto.JoinRequestReceipt;
import com.clubee.server.modules.roster.dto.JoinRequestResponse;
import com.clubee.server.modules.roster.dto.MemberContactResponse;
import com.clubee.server.modules.roster.dto.PastMembershipResponse;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.entity.MemberInvitation;
import com.clubee.server.modules.roster.repository.MemberInvitationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class JoinRequestService {

	private static final int DEFAULT_SIZE = 20;

	private static final int INTRODUCTION_MIN = 10;

	private static final int INTRODUCTION_MAX = 500;

	private final RosterGate gate;

	private final ClubMutationLock locks;

	private final ClubMembershipPolicyQuery clubs;

	private final AccountProfileQuery profiles;

	private final MembershipQuery memberships;

	private final MembershipRecords records;

	private final MembershipLedger ledger;

	private final MemberContexts contexts;

	private final MemberActions actions;

	private final InvitationService invitationService;

	private final MemberInvitationRepository invitations;

	private final RosterPeople people;

	private final MemberAudit audit;

	private final Clock clock;

	@Transactional
	public JoinRequestReceipt request(String clubId, UUID accountId, CreateJoinRequest request) {
		UUID id = QueryParams.uuid(clubId).orElseThrow(RosterGate::clubNotFound);
		locks.acquire(id);
		ClubMembershipPolicy club = clubs.find(id).orElseThrow(RosterGate::clubNotFound);
		memberships.findCurrent(id, accountId).ifPresent(current -> {
			throw new BusinessException(ErrorCode.ALREADY_MEMBER, current.status().label());
		});
		if (club.dissolved()) {
			throw new BusinessException(ErrorCode.CLUB_DISSOLVED).withDetail("error.join.dissolved");
		}
		Instant now = Instant.now(clock);
		MemberInvitation invitation = request.invitationToken() == null ? null
			: invitationService.requireUsable(id, request.invitationToken(), accountId, now);
		String introduction = request.introduction() == null ? "" : request.introduction().strip();
		if (introduction.length() < INTRODUCTION_MIN || introduction.length() > INTRODUCTION_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.join.validation")
				.withFieldError("introduction", "validation.join.introduction");
		}
		if (club.collectsStudentId() && studentOf(accountId) == null) {
			throw new BusinessException(ErrorCode.STUDENT_INFO_MISSING);
		}
		MembershipRecord created = ledger.request(id, accountId, introduction,
			invitation == null ? null : invitation.getId(), now);
		if (invitation != null) {
			invitationService.use(invitation);
		}
		audit.statusChanged(created, accountId, null, null);
		return new JoinRequestReceipt(created.id(), created.status(), created.requestedAt());
	}

	@Transactional(readOnly = true)
	public PageResponse<JoinRequestResponse> list(String clubId, UUID accountId, int page, int size) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		RosterGate.require(viewer, Permission.MEM_03, "error.join.forbidden.view");
		List<MembershipRecord> waiting = records.findByClub(viewer.clubId(), Set.of(MemberStatus.PENDING)).stream()
			.sorted(Comparator.comparing(MembershipRecord::requestedAt).thenComparing(MembershipRecord::id))
			.toList();
		PageResponse<MembershipRecord> slice = Pages.slice(waiting, page, size, DEFAULT_SIZE, Function.identity());
		return new PageResponse<>(responses(viewer, slice.content()), slice.page(), slice.size(),
			slice.totalElements(), slice.totalPages());
	}

	private List<JoinRequestResponse> responses(RosterViewer viewer, List<MembershipRecord> requests) {
		Set<UUID> applicants = requests.stream().map(MembershipRecord::accountId).collect(Collectors.toSet());
		MemberContext context = contexts.load(viewer, applicants);
		Map<UUID, List<PastMembershipResponse>> past = records.findByPeople(viewer.clubId(), applicants).stream()
			.filter(membership -> membership.status() == MemberStatus.LEFT)
			.collect(Collectors.groupingBy(MembershipRecord::accountId,
				Collectors.mapping(context::past, Collectors.toList())));
		Map<UUID, UUID> inviters = invitations
			.findByIdIn(requests.stream().map(MembershipRecord::invitationId).filter(Objects::nonNull).toList())
			.stream()
			.collect(Collectors.toMap(MemberInvitation::getId, MemberInvitation::getCreatedBy));
		Map<UUID, PersonRefResponse> names = people.of(inviters.values());
		return requests.stream()
			.map(request -> response(viewer, context, request, past.getOrDefault(request.accountId(), List.of()),
				request.invitationId() == null || !inviters.containsKey(request.invitationId()) ? null
					: names.get(inviters.get(request.invitationId()))))
			.toList();
	}

	private JoinRequestResponse response(RosterViewer viewer, MemberContext context, MembershipRecord request,
		List<PastMembershipResponse> past, PersonRefResponse invitedBy) {
		AccountProfile profile = context.profiles().get(request.accountId());
		StudentInfo student = profile == null || !viewer.club().collectsStudentId() ? null : profile.studentInfo();
		return new JoinRequestResponse(request.id(), context.person(request.accountId()),
			new MemberContactResponse(profile == null ? "" : profile.email(), profile == null ? null : profile.phone()),
			student == null ? null : student.studentId(), student == null ? null : student.facultyName(),
			student == null ? null : student.className(),
			request.introduction() == null ? "" : request.introduction(), request.requestedAt(), invitedBy, past,
			actions.ofRequest(viewer, request), request.version(), true);
	}

	private StudentInfo studentOf(UUID accountId) {
		AccountProfile profile = profiles.profilesOf(List.of(accountId)).get(accountId);
		return profile == null ? null : profile.studentInfo();
	}

}
