package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.club.api.ClubMembershipPolicyQuery;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RosterGate {

	private final ClubMembershipPolicyQuery clubs;

	private final MembershipQuery memberships;

	private final MembershipRecords records;

	private final ClubAccess access;

	private final ClubMutationLock locks;

	RosterViewer enter(String clubId, UUID accountId) {
		return enter(QueryParams.uuid(clubId).orElseThrow(RosterGate::notMember), accountId);
	}

	RosterViewer enterForWrite(String clubId, UUID accountId) {
		return enterForWrite(clubId, accountId, Set.of());
	}

	RosterViewer enterForWrite(String clubId, UUID accountId, Set<UUID> otherClubs) {
		UUID id = QueryParams.uuid(clubId).orElseThrow(RosterGate::notMember);
		Set<UUID> clubsToLock = new HashSet<>(otherClubs);
		clubsToLock.add(id);
		locks.acquireAll(clubsToLock);
		return enter(id, accountId);
	}

	RosterViewer enterExisting(String clubId, UUID accountId) {
		UUID id = clubIdOf(clubId);
		requireClub(id);
		return enter(id, accountId);
	}

	RosterViewer enterExistingForWrite(String clubId, UUID accountId) {
		UUID id = clubIdOf(clubId);
		locks.acquire(id);
		requireClub(id);
		return enter(id, accountId);
	}

	MembershipRecord requireMember(RosterViewer viewer, String membershipId) {
		return QueryParams.uuid(membershipId)
			.flatMap(id -> records.find(viewer.clubId(), id))
			.filter(MembershipRecord::hasJoined)
			.orElseThrow(RosterGate::memberNotFound);
	}

	static void require(RosterViewer viewer, Permission permission, String detailKey) {
		if (!viewer.has(permission)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
		}
	}

	static void requireVersion(Long requested, long current, String detailKey) {
		if (requested == null || requested != current) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

	static BusinessException memberNotFound() {
		return new BusinessException(ErrorCode.MEMBER_NOT_FOUND).withDetail("error.member.notFound");
	}

	private RosterViewer enter(UUID clubId, UUID accountId) {
		ClubMembershipPolicy club = clubs.find(clubId).orElseThrow(RosterGate::notMember);
		memberships.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(RosterGate::notMember);
		return new RosterViewer(club, accountId, access.permissionsAt(clubId, accountId, AccessScope.club()));
	}

	private void requireClub(UUID clubId) {
		if (clubs.find(clubId).isEmpty()) {
			throw clubNotFound();
		}
	}

	private static UUID clubIdOf(String clubId) {
		return QueryParams.uuid(clubId).orElseThrow(RosterGate::clubNotFound);
	}

	static BusinessException clubNotFound() {
		return new BusinessException(ErrorCode.CLUB_NOT_FOUND);
	}

	private static BusinessException notMember() {
		return new BusinessException(ErrorCode.NOT_A_MEMBER);
	}

}
