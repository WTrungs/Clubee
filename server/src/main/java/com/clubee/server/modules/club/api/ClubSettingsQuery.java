package com.clubee.server.modules.club.api;

import java.util.UUID;

public interface ClubSettingsQuery {

	ClubAttendanceSettings attendanceSettingsOf(UUID clubId);

	ClubActivitySettings activitySettingsOf(UUID clubId);

}
