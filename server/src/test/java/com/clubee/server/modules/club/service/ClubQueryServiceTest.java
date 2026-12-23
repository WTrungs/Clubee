package com.clubee.server.modules.club.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubSettingsValues;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClubQueryServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private ClubSettingsRepository settingsRepository;

	@Test
	void leaderboardFlagFallsBackToDefaultsWithoutSettings() {
		when(settingsRepository.findByClubId(CLUB_ID)).thenReturn(Optional.empty());

		assertThat(new ClubQueryService(clubRepository, settingsRepository).contributionLeaderboardEnabled(CLUB_ID))
			.isEqualTo(ClubSettingsValues.DEFAULTS.contributionLeaderboardEnabled());
	}

	@Test
	void leaderboardFlagFollowsSavedSettings() {
		ClubSettings settings = ClubSettings.defaults(CLUB_ID);
		ClubSettingsValues defaults = ClubSettingsValues.DEFAULTS;
		settings.change(new ClubSettingsValues(defaults.probationStep(), !defaults.contributionLeaderboardEnabled(),
			defaults.inviteLinkDays(), defaults.registrationCancelHours(), defaults.rescheduleConfirmHours(),
			defaults.attendanceLeadMinutes(), defaults.attendanceQrRotateSeconds(), defaults.attendanceEditHours(),
			defaults.taskReminderDays(), defaults.taskOverloadThreshold(), defaults.expenseReceiptThreshold(),
			defaults.advanceSettleDays(), defaults.semester1Start(), defaults.semester2Start(),
			defaults.summerStart()), UUID.randomUUID(), Instant.now());
		when(settingsRepository.findByClubId(CLUB_ID)).thenReturn(Optional.of(settings));

		assertThat(new ClubQueryService(clubRepository, settingsRepository).contributionLeaderboardEnabled(CLUB_ID))
			.isEqualTo(!defaults.contributionLeaderboardEnabled());
	}

}
