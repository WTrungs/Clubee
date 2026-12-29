package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubSettingsQueryService implements ClubSettingsQuery {

	private final ClubSettingsRepository settingsRepository;

	@Override
	@Transactional(readOnly = true)
	public ClubAttendanceSettings attendanceSettingsOf(UUID clubId) {
		return settingsRepository.findByClubId(clubId)
			.map(ClubSettingsQueryService::toAttendanceSettings)
			.orElse(ClubAttendanceSettings.DEFAULTS);
	}

	@Override
	@Transactional(readOnly = true)
	public ClubActivitySettings activitySettingsOf(UUID clubId) {
		return settingsRepository.findByClubId(clubId)
			.map(settings -> new ClubActivitySettings(
				settings.getRegistrationCancelHours(),
				settings.getRescheduleConfirmHours(),
				settings.getTaskReminderDays(),
				settings.getTaskOverloadThreshold()))
			.orElse(ClubActivitySettings.DEFAULTS);
	}

	private static ClubAttendanceSettings toAttendanceSettings(ClubSettings settings) {
		return new ClubAttendanceSettings(
			settings.getRegistrationCancelHours(),
			settings.getAttendanceLeadMinutes(),
			settings.getAttendanceQrRotateSeconds(),
			settings.getAttendanceEditHours());
	}

}
