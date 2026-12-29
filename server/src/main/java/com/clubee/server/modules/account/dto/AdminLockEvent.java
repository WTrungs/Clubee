package com.clubee.server.modules.account.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminLockEvent(String action, Instant at, Person by, String reason) {
	public record Person(UUID id, String fullName, String avatarUrl) {
	}
}
