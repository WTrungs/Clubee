package com.clubee.server.modules.contribution.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record LeaderboardRowResponse(int rank, PersonRefResponse person, String departmentName, long total,
	@JsonProperty("isMe") boolean isMe) {
}
