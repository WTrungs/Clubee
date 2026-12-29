package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.org.api.ClubScopeQuery;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubScopeQueryImpl implements ClubScopeQuery {
	private final ClubRepository clubs;

	@Override
	@Transactional(readOnly = true)
	public Optional<String> nameOf(UUID clubId) {
		return clubs.findById(clubId).map(club -> club.getName());
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isDissolved(UUID clubId) {
		return clubs.findById(clubId).filter(club -> club.isDissolved()).isPresent();
	}
}
