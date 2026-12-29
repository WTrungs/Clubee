package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubSettingsValues;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClubQueryService implements ClubQuery {

	private final ClubRepository clubRepository;

	private final ClubSettingsRepository settingsRepository;

	ClubQueryService(ClubRepository clubRepository, ClubSettingsRepository settingsRepository) {
		this.clubRepository = clubRepository;
		this.settingsRepository = settingsRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ClubSnapshot> find(UUID clubId) {
		return clubRepository.findById(clubId)
			.map(club -> new ClubSnapshot(club.getId(), club.getName(), club.getFoundedOn(), club.isDissolved()));
	}

	@Override
	@Transactional(readOnly = true)
	public ClubFinanceSettings financeSettingsOf(UUID clubId) {
		ClubSettingsValues values = settingsRepository.findByClubId(clubId)
			.map(ClubSettings::values)
			.orElse(ClubSettingsValues.DEFAULTS);
		return new ClubFinanceSettings(values.expenseReceiptThreshold(), values.advanceSettleDays(),
			values.semester1Start(), values.semester2Start(), values.summerStart());
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> dissolvedAmong(Collection<UUID> clubIds) {
		return clubIds.isEmpty() ? Set.of() : clubRepository.findByIdIn(clubIds).stream()
			.filter(Club::isDissolved)
			.map(Club::getId)
			.collect(Collectors.toSet());
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, String> namesOf(Collection<UUID> clubIds) {
		if (clubIds.isEmpty()) {
			return Map.of();
		}
		return clubRepository.findByIdIn(clubIds).stream().collect(Collectors.toMap(Club::getId, Club::getName));
	}

	@Override
	@Transactional(readOnly = true)
	public boolean contributionLeaderboardEnabled(UUID clubId) {
		return settingsRepository.findByClubId(clubId)
			.map(ClubSettings::values)
			.orElse(ClubSettingsValues.DEFAULTS)
			.contributionLeaderboardEnabled();
	}

}
