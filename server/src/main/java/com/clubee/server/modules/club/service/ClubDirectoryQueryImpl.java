package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.club.api.ClubSummaryRef;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubDirectoryQueryImpl implements ClubDirectoryQuery {

	private final ClubRepository clubRepository;

	@Override
	@Transactional(readOnly = true)
	public Optional<ClubSummaryRef> findActiveClub(UUID clubId) {
		return clubRepository.findById(clubId)
			.filter(c -> c.getStatus() == ClubStatus.ACTIVE)
			.map(c -> new ClubSummaryRef(c.getId(), c.getName()));
	}

}
