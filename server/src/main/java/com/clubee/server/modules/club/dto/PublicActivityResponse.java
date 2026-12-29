package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.api.PublicActivity;
import java.time.Instant;

public record PublicActivityResponse(String id, String name, Instant startAt, Instant endAt, String format,
	String location, String excerpt) {

	public static PublicActivityResponse from(PublicActivity activity) {
		return new PublicActivityResponse(activity.id().toString(), activity.name(), activity.startAt(),
			activity.endAt(), activity.format(), Texts.trimToNull(activity.location()),
			Excerpts.of(activity.description()));
	}

}
