package com.clubee.server.modules.club.api;

public record ClubActivitySettings(
		int registrationCancelHours,
		int rescheduleConfirmHours,
		int taskReminderDays,
		int taskOverloadThreshold) {

	public static final ClubActivitySettings DEFAULTS = new ClubActivitySettings(24, 48, 1, 5);

}
