package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import com.clubee.server.modules.club.repository.ClubRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubProvisioningService implements ClubProvisioning {

	private final ClubRepository clubRepository;

	private final ClubService clubService;

	@Override
	@Transactional
	public boolean createIfMissing(UUID founderAccountId, NewClub club) {
		if (clubRepository.existsByName(club.name())) {
			return false;
		}
		clubService.establish(founderAccountId, club.name(), club.shortName(), club.field(), club.description());
		return true;
	}

}
