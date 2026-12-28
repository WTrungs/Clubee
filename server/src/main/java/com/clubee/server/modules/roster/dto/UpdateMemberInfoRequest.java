package com.clubee.server.modules.roster.dto;

import tools.jackson.databind.JsonNode;

public record UpdateMemberInfoRequest(JsonNode displayTitle, JsonNode internalNote, JsonNode joinedOn,
	JsonNode version) {
}
