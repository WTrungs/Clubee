package com.clubee.server.modules.club.api;

import java.time.Instant;
import java.util.UUID;

public record PublicActivity(UUID id, String name, String description, Instant startAt, Instant endAt, String format,
	String location) {

}
