package com.clubee.server.modules.club.service;

import com.clubee.server.modules.account.api.AdminClubProvider;
import com.clubee.server.modules.account.api.AdminClubView;
import com.clubee.server.modules.account.api.AdminMembership;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AdminClubProviderService implements AdminClubProvider {
	private final ClubRepository clubs;
	private final MembershipQuery memberships;

	@Override
	@Transactional(readOnly = true)
	public List<AdminClubView> list() {
		return clubs.findAll().stream().map(club -> new AdminClubView(club.getId(), club.getName(), club.getShortName(),
			club.getField(), club.getStatus().name(), null, club.getFoundedOn(), memberships.countRoster(club.getId())))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<AdminMembership> membershipsOf(UUID accountId) {
		return memberships.findHistoryByAccount(accountId).stream()
			.map(item -> clubs.findById(item.clubId())
				.map(club -> new AdminMembership(club.getId(), club.getName(), item.status().name(), item.joinedOn(), item.leftOn()))
				.orElse(null))
			.filter(java.util.Objects::nonNull)
			.toList();
	}
}
