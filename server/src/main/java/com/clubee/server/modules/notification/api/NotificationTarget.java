package com.clubee.server.modules.notification.api;

import java.util.Objects;
import java.util.UUID;

public record NotificationTarget(NotificationTargetType type, UUID clubId, String id) {

	public NotificationTarget {
		Objects.requireNonNull(type, "type");
	}

	public static NotificationTarget club(UUID clubId) {
		return new NotificationTarget(NotificationTargetType.CLUB, clubId, null);
	}

	public static NotificationTarget members(UUID clubId, String tab) {
		return new NotificationTarget(NotificationTargetType.MEMBERS, clubId, tab);
	}

	public static NotificationTarget structure(UUID clubId) {
		return new NotificationTarget(NotificationTargetType.STRUCTURE, clubId, null);
	}

	public static NotificationTarget invitation(UUID clubId, String token) {
		return new NotificationTarget(NotificationTargetType.INVITATION, clubId, token);
	}

	public static NotificationTarget directory() {
		return new NotificationTarget(NotificationTargetType.DIRECTORY, null, null);
	}

	public static NotificationTarget event(UUID clubId, UUID eventId) {
		return new NotificationTarget(NotificationTargetType.EVENT, clubId, eventId.toString());
	}

	public static NotificationTarget eventShared(UUID clubId) {
		return new NotificationTarget(NotificationTargetType.EVENT_SHARED, clubId, null);
	}

	public static NotificationTarget session(UUID clubId, UUID sessionId) {
		return new NotificationTarget(NotificationTargetType.SESSION, clubId, sessionId.toString());
	}

	public static NotificationTarget task(UUID clubId, UUID taskId) {
		return new NotificationTarget(NotificationTargetType.TASK, clubId, taskId.toString());
	}

	public static NotificationTarget assetLoan(UUID clubId, UUID loanId) {
		return new NotificationTarget(NotificationTargetType.ASSET_LOAN, clubId, loanId.toString());
	}

	public static NotificationTarget finance(UUID clubId, UUID transactionId) {
		return new NotificationTarget(NotificationTargetType.FINANCE, clubId, transactionId.toString());
	}

	public static NotificationTarget advance(UUID clubId, UUID advanceId) {
		return new NotificationTarget(NotificationTargetType.ADVANCE, clubId, advanceId.toString());
	}

	public static NotificationTarget dues(UUID clubId, UUID campaignId) {
		return new NotificationTarget(NotificationTargetType.DUES, clubId, campaignId.toString());
	}

	public static NotificationTarget contribution(UUID clubId) {
		return new NotificationTarget(NotificationTargetType.CONTRIBUTION, clubId, null);
	}

}
