package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubSettingsValues;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubProvisioningService implements ClubProvisioning {

	private final ClubRepository clubRepository;

	private final ClubSettingsRepository settingsRepository;

	private final ClubService clubService;

	private final Clock clock;

	@Override
	@Transactional
	public boolean createIfMissing(UUID founderAccountId, NewClub club) {
		if (clubRepository.existsByName(club.name())) {
			return false;
		}
		Club created = clubService.establish(founderAccountId, club.name(), club.shortName(), club.field(),
			club.description(), club.foundedOn());
		created.updateProfile(club.name(), club.shortName(), club.field(), club.description(),
			club.contactEmail(), club.contactPhone(), club.contactUrl(),
			club.rules() == null ? "" : club.rules(), club.collectsStudentId());
		clubRepository.saveAndFlush(created);
		settingsRepository.findByClubId(created.getId()).ifPresent(settings -> {
			ClubSettingsValues current = settings.values();
			ClubSettingsValues updated = new ClubSettingsValues(
				club.probationStep(),
				club.contributionLeaderboardEnabled(),
				current.inviteLinkDays(),
				current.registrationCancelHours(),
				current.rescheduleConfirmHours(),
				current.attendanceLeadMinutes(),
				current.attendanceQrRotateSeconds(),
				current.attendanceEditHours(),
				current.taskReminderDays(),
				current.taskOverloadThreshold(),
				current.expenseReceiptThreshold(),
				current.advanceSettleDays(),
				current.semester1Start(),
				current.semester2Start(),
				current.summerStart());
			if (settings.change(updated, founderAccountId, Instant.now(clock))) {
				settingsRepository.saveAndFlush(settings);
			}
		});
		return true;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UUID> findIdByName(String name) {
		return clubRepository.findByName(name).map(Club::getId);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasLogo(UUID clubId) {
		return clubRepository.findById(clubId).map(club -> club.getLogoFileId() != null).orElse(false);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasCover(UUID clubId) {
		return clubRepository.findById(clubId).map(club -> club.getCoverFileId() != null).orElse(false);
	}

	@Override
	@Transactional
	public void attachImages(UUID clubId, UUID logoFileId, UUID coverFileId) {
		clubRepository.findById(clubId).ifPresent(club -> {
			boolean changed = false;
			if (logoFileId != null && club.getLogoFileId() == null) {
				club.changeLogo(logoFileId);
				changed = true;
			}
			if (coverFileId != null && club.getCoverFileId() == null) {
				club.changeCover(coverFileId);
				changed = true;
			}
			if (changed) {
				clubRepository.saveAndFlush(club);
			}
		});
	}

}
