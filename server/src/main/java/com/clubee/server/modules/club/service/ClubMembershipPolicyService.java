package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.club.api.ClubMembershipPolicyQuery;
import com.clubee.server.modules.club.api.ClubPublicInfo;
import com.clubee.server.modules.club.dto.ClubImageUrls;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubSettingsValues;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubMembershipPolicyService implements ClubMembershipPolicyQuery {

	private final ClubRepository clubs;

	private final ClubSettingsRepository settings;

	@Override
	@Transactional(readOnly = true)
	public Optional<ClubMembershipPolicy> find(UUID clubId) {
		return clubs.findById(clubId).map(this::toPolicy);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ClubPublicInfo> findPublicInfo(UUID clubId, boolean member) {
		return clubs.findById(clubId)
			.map(club -> new ClubPublicInfo(club.getId(), club.getName(), club.getShortName(), club.getField(),
				club.getDescription(), ClubImageUrls.logo(club, member), ClubImageUrls.cover(club, member),
				club.getContactEmail(), club.getContactPhone(), club.getContactUrl(), club.isCollectsStudentId()));
	}

	private ClubMembershipPolicy toPolicy(Club club) {
		ClubSettingsValues values = settings.findByClubId(club.getId())
			.map(ClubSettings::values)
			.orElse(ClubSettingsValues.DEFAULTS);
		return new ClubMembershipPolicy(club.getId(), club.getName(), club.getShortName(), club.getFoundedOn(),
			club.isDissolved(), club.isCollectsStudentId(), values.probationStep(), values.inviteLinkDays());
	}

}
