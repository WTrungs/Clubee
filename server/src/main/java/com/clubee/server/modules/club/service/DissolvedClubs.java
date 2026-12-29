package com.clubee.server.modules.club.service;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerMapping;

@Component
@RequiredArgsConstructor
class DissolvedClubs {

	private final ClubRepository clubs;

	private final MembershipQuery memberships;

	boolean ownsRequest(HttpServletRequest request) {
		return clubIdOf(request).filter(clubId -> clubs.existsByIdAndStatus(clubId, ClubStatus.DISSOLVED))
			.filter(this::isMember)
			.isPresent();
	}

	private boolean isMember(UUID clubId) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication != null && authentication.getPrincipal() instanceof CurrentUser user
			&& memberships.findCurrent(clubId, user.id()).filter(MembershipView::canAccessClub).isPresent();
	}

	private static Optional<UUID> clubIdOf(HttpServletRequest request) {
		Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		if (pattern == null || !pattern.toString().startsWith("/api/v1/clubs/{clubId}")) {
			return Optional.empty();
		}
		return request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables
			&& variables.get("clubId") instanceof String clubId ? QueryParams.uuid(clubId) : Optional.empty();
	}

}
