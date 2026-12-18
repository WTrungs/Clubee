package com.clubee.server.modules.club.entity;

public record ClubSettingsValues(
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
		String summerStart) {

	public static final ClubSettingsValues DEFAULTS = new ClubSettingsValues(
		true, false, 7, 24, 48, 15, 30, 48, 1, 5, 200_000, 14, "09-01", "02-01", null);

}
