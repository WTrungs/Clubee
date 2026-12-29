package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class ClubGuard {

	record Entry(Club club, MembershipView membership) {
	}

	private final ClubRepository clubRepository;

	private final MembershipQuery membershipQuery;

	ClubGuard(ClubRepository clubRepository, MembershipQuery membershipQuery) {
		this.clubRepository = clubRepository;
		this.membershipQuery = membershipQuery;
	}

	Entry read(UUID clubId, UUID accountId) {
		Club club = find(clubId);
		MembershipView membership = membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		return new Entry(club, membership);
	}

	Entry view(UUID clubId, UUID accountId) {
		Club club = find(clubId);
		MembershipView membership = membershipQuery.findCurrent(clubId, accountId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		if (!membership.canAccessClub()) {
			throw new BusinessException(ErrorCode.MEMBERSHIP_PENDING);
		}
		return new Entry(club, membership);
	}

	Entry write(UUID clubId, UUID accountId) {
		Entry entry = read(clubId, accountId);
		if (entry.club().isDissolved()) {
			throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
		}
		return entry;
	}

	Club active(UUID clubId) {
		Club club = find(clubId);
		if (!club.isActive()) {
			throw new BusinessException(ErrorCode.CLUB_NOT_FOUND);
		}
		return club;
	}

	Club visible(UUID clubId, UUID viewerId) {
		Club club = find(clubId);
		if (!club.isActive() && !isMember(clubId, viewerId)) {
			throw new BusinessException(ErrorCode.CLUB_NOT_FOUND);
		}
		return club;
	}

	static void requireVersion(Long requested, long current, String detailKey) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

	private boolean isMember(UUID clubId, UUID viewerId) {
		return viewerId != null && membershipQuery.findCurrent(clubId, viewerId)
			.filter(MembershipView::canAccessClub)
			.isPresent();
	}

	private Club find(UUID clubId) {
		return clubRepository.findById(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
	}

}
