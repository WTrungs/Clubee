package com.clubee.server.modules.club.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "club_settings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClubSettings extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "probation_step", nullable = false)
	private boolean probationStep;

	@Column(name = "contribution_leaderboard_enabled", nullable = false)
	private boolean contributionLeaderboardEnabled;

	@Column(name = "invite_link_days", nullable = false)
	private int inviteLinkDays;

	@Column(name = "registration_cancel_hours", nullable = false)
	private int registrationCancelHours;

	@Column(name = "reschedule_confirm_hours", nullable = false)
	private int rescheduleConfirmHours;

	@Column(name = "attendance_lead_minutes", nullable = false)
	private int attendanceLeadMinutes;

	@Column(name = "attendance_qr_rotate_seconds", nullable = false)
	private int attendanceQrRotateSeconds;

	@Column(name = "attendance_edit_hours", nullable = false)
	private int attendanceEditHours;

	@Column(name = "task_reminder_days", nullable = false)
	private int taskReminderDays;

	@Column(name = "task_overload_threshold", nullable = false)
	private int taskOverloadThreshold;

	@Column(name = "expense_receipt_threshold", nullable = false)
	private int expenseReceiptThreshold;

	@Column(name = "advance_settle_days", nullable = false)
	private int advanceSettleDays;

	@Column(name = "semester1_start", nullable = false, length = 5)
	private String semester1Start;

	@Column(name = "semester2_start", nullable = false, length = 5)
	private String semester2Start;

	@Column(name = "summer_start", length = 5)
	private String summerStart;

	@Column(name = "updated_by")
	private UUID updatedBy;

	@Column(name = "changed_at")
	private Instant changedAt;

	public static ClubSettings defaults(UUID clubId) {
		ClubSettings settings = new ClubSettings();
		settings.clubId = clubId;
		settings.assign(ClubSettingsValues.DEFAULTS);
		return settings;
	}

	public boolean change(ClubSettingsValues values, UUID actorId, Instant at) {
		if (values().equals(values)) {
			return false;
		}
		assign(values);
		updatedBy = actorId;
		changedAt = at;
		return true;
	}

	public ClubSettingsValues values() {
		return new ClubSettingsValues(probationStep, contributionLeaderboardEnabled, inviteLinkDays,
			registrationCancelHours, rescheduleConfirmHours, attendanceLeadMinutes, attendanceQrRotateSeconds,
			attendanceEditHours, taskReminderDays, taskOverloadThreshold, expenseReceiptThreshold, advanceSettleDays,
			semester1Start, semester2Start, summerStart);
	}

	private void assign(ClubSettingsValues values) {
		probationStep = values.probationStep();
		contributionLeaderboardEnabled = values.contributionLeaderboardEnabled();
		inviteLinkDays = values.inviteLinkDays();
		registrationCancelHours = values.registrationCancelHours();
		rescheduleConfirmHours = values.rescheduleConfirmHours();
		attendanceLeadMinutes = values.attendanceLeadMinutes();
		attendanceQrRotateSeconds = values.attendanceQrRotateSeconds();
		attendanceEditHours = values.attendanceEditHours();
		taskReminderDays = values.taskReminderDays();
		taskOverloadThreshold = values.taskOverloadThreshold();
		expenseReceiptThreshold = values.expenseReceiptThreshold();
		advanceSettleDays = values.advanceSettleDays();
		semester1Start = values.semester1Start();
		semester2Start = values.semester2Start();
		summerStart = values.summerStart();
	}

}
