package com.clubee.server.modules.term.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;

public record HandoverConfirmationRequest(JsonNode body) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static HandoverConfirmationRequest fromJson(JsonNode body) {
        return new HandoverConfirmationRequest(body);
    }
}
