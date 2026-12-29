package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.repository.ClubNewsRepository;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class NewsGate {

	record Viewer(Club club, Set<Permission> permissions) {

		boolean can(Permission permission) {
			return permissions.contains(permission);
		}

		void require(Permission permission) {
			if (!can(permission)) {
				throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.news.forbidden");
			}
		}

		void requireOpenClub() {
			if (club.isDissolved()) {
				throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
			}
		}

	}

	private final ClubRepository clubRepository;

	private final ClubNewsRepository newsRepository;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	Viewer enter(UUID clubId, UUID accountId) {
		boolean member = membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.isPresent();
		if (!member) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		Club club = clubRepository.findById(clubId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		return new Viewer(club, clubAccess.permissionsAt(clubId, accountId, AccessScope.club()));
	}

	ClubNews find(UUID clubId, String newsId) {
		return QueryParams.uuid(newsId)
			.flatMap(id -> newsRepository.findByIdAndClubId(id, clubId))
			.orElseThrow(() -> new BusinessException(ErrorCode.NEWS_NOT_FOUND));
	}

	ClubNews findForUpdate(UUID clubId, String newsId) {
		return QueryParams.uuid(newsId)
			.flatMap(id -> newsRepository.findByIdAndClubIdForUpdate(id, clubId))
			.orElseThrow(() -> new BusinessException(ErrorCode.NEWS_NOT_FOUND));
	}

	ClubNews findPublished(UUID clubId, String newsId) {
		ClubNews news = find(clubId, newsId);
		if (!news.isPublished()) {
			throw new BusinessException(ErrorCode.NEWS_NOT_FOUND);
		}
		return news;
	}

}
