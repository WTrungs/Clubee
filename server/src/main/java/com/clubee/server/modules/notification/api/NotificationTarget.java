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

	public static NotificationTarget event(UUID clubId, UUID eventId) {
		return new NotificationTarget(NotificationTargetType.EVENT, clubId, eventId.toString());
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
