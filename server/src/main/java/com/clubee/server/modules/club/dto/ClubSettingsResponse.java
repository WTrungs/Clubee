package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.ClubSettings;
import java.time.Instant;

public record ClubSettingsResponse(
		boolean probationStep,
		boolean contributionLeaderboardEnabled,
		int inviteLinkDays,
		int registrationCancelHours,
		int rescheduleConfirmHours,
		int attendanceLeadMinutes,
		int attendanceQrRotateSeconds,
		int attendanceEditHours,
		int taskReminderDays,
		int taskOverloadThreshold,
		int expenseReceiptThreshold,
		int advanceSettleDays,
		String semester1Start,
		String semester2Start,
		String summerStart,
		Instant updatedAt,
		PersonRefResponse updatedBy,
		long version) {

	public static ClubSettingsResponse from(ClubSettings settings, PersonRefResponse updatedBy) {
		return new ClubSettingsResponse(
			settings.isProbationStep(),
			settings.isContributionLeaderboardEnabled(),
			settings.getInviteLinkDays(),
			settings.getRegistrationCancelHours(),
			settings.getRescheduleConfirmHours(),
			settings.getAttendanceLeadMinutes(),
			settings.getAttendanceQrRotateSeconds(),
			settings.getAttendanceEditHours(),
			settings.getTaskReminderDays(),
			settings.getTaskOverloadThreshold(),
			settings.getExpenseReceiptThreshold(),
			settings.getAdvanceSettleDays(),
			settings.getSemester1Start(),
			settings.getSemester2Start(),
			settings.getSummerStart(),
			settings.getChangedAt(),
			updatedBy,
			settings.getVersion());
	}

}
