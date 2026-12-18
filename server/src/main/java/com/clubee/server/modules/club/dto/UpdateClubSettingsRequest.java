package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.ClubSettingsValues;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

@SemesterOrder
public record UpdateClubSettingsRequest(
		@NotNull(message = "{validation.settings.probationStep.required}")
		Boolean probationStep,

		@NotNull(message = "{validation.settings.contributionLeaderboardEnabled.required}")
		Boolean contributionLeaderboardEnabled,

		@NotNull(message = "{validation.settings.inviteLinkDays.range}")
		@DecimalMin(value = "1", message = "{validation.settings.inviteLinkDays.range}")
		@DecimalMax(value = "30", message = "{validation.settings.inviteLinkDays.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.inviteLinkDays.range}")
		BigDecimal inviteLinkDays,

		@NotNull(message = "{validation.settings.registrationCancelHours.range}")
		@DecimalMin(value = "0", message = "{validation.settings.registrationCancelHours.range}")
		@DecimalMax(value = "168", message = "{validation.settings.registrationCancelHours.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.registrationCancelHours.range}")
		BigDecimal registrationCancelHours,

		@NotNull(message = "{validation.settings.rescheduleConfirmHours.range}")
		@DecimalMin(value = "1", message = "{validation.settings.rescheduleConfirmHours.range}")
		@DecimalMax(value = "168", message = "{validation.settings.rescheduleConfirmHours.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.rescheduleConfirmHours.range}")
		BigDecimal rescheduleConfirmHours,

		@NotNull(message = "{validation.settings.attendanceLeadMinutes.range}")
		@DecimalMin(value = "0", message = "{validation.settings.attendanceLeadMinutes.range}")
		@DecimalMax(value = "120", message = "{validation.settings.attendanceLeadMinutes.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.attendanceLeadMinutes.range}")
		BigDecimal attendanceLeadMinutes,

		@NotNull(message = "{validation.settings.attendanceQrRotateSeconds.range}")
		@DecimalMin(value = "10", message = "{validation.settings.attendanceQrRotateSeconds.range}")
		@DecimalMax(value = "300", message = "{validation.settings.attendanceQrRotateSeconds.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.attendanceQrRotateSeconds.range}")
		BigDecimal attendanceQrRotateSeconds,

		@NotNull(message = "{validation.settings.attendanceEditHours.range}")
		@DecimalMin(value = "1", message = "{validation.settings.attendanceEditHours.range}")
		@DecimalMax(value = "720", message = "{validation.settings.attendanceEditHours.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.attendanceEditHours.range}")
		BigDecimal attendanceEditHours,

		@NotNull(message = "{validation.settings.taskReminderDays.range}")
		@DecimalMin(value = "0", message = "{validation.settings.taskReminderDays.range}")
		@DecimalMax(value = "14", message = "{validation.settings.taskReminderDays.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.taskReminderDays.range}")
		BigDecimal taskReminderDays,

		@NotNull(message = "{validation.settings.taskOverloadThreshold.range}")
		@DecimalMin(value = "1", message = "{validation.settings.taskOverloadThreshold.range}")
		@DecimalMax(value = "30", message = "{validation.settings.taskOverloadThreshold.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.taskOverloadThreshold.range}")
		BigDecimal taskOverloadThreshold,

		@NotNull(message = "{validation.settings.expenseReceiptThreshold.range}")
		@DecimalMin(value = "0", message = "{validation.settings.expenseReceiptThreshold.range}")
		@DecimalMax(value = "100000000", message = "{validation.settings.expenseReceiptThreshold.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.expenseReceiptThreshold.range}")
		BigDecimal expenseReceiptThreshold,

		@NotNull(message = "{validation.settings.advanceSettleDays.range}")
		@DecimalMin(value = "1", message = "{validation.settings.advanceSettleDays.range}")
		@DecimalMax(value = "90", message = "{validation.settings.advanceSettleDays.range}")
		@Digits(integer = 9, fraction = 0, message = "{validation.settings.advanceSettleDays.range}")
		BigDecimal advanceSettleDays,

		String semester1Start,

		String semester2Start,

		String summerStart,

		Long version) {

	public ClubSettingsValues toValues() {
		return new ClubSettingsValues(
			probationStep,
			contributionLeaderboardEnabled,
			inviteLinkDays.intValueExact(),
			registrationCancelHours.intValueExact(),
			rescheduleConfirmHours.intValueExact(),
			attendanceLeadMinutes.intValueExact(),
			attendanceQrRotateSeconds.intValueExact(),
			attendanceEditHours.intValueExact(),
			taskReminderDays.intValueExact(),
			taskOverloadThreshold.intValueExact(),
			expenseReceiptThreshold.intValueExact(),
			advanceSettleDays.intValueExact(),
			semester1Start,
			semester2Start,
			summerStart);
	}

}
