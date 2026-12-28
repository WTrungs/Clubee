package com.clubee.server.modules.roster.dto;

import tools.jackson.databind.JsonNode;

public record DepartmentTransferRequest(String toDepartmentId, JsonNode members) {
}
