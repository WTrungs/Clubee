package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubDirectory;
import com.clubee.server.modules.club.api.ClubIdentity;
import com.clubee.server.modules.club.repository.ClubRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubIdentityService implements ClubDirectory {
	private final ClubRepository clubs;

	@Override
	@Transactional(readOnly = true)
	public Optional<ClubIdentity> find(UUID clubId) {
		return clubs.findById(clubId).map(club -> new ClubIdentity(club.getId(), club.getName()));
	}
}
