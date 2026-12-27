package com.clubee.server.modules.term.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;

public record CompleteHandoverRequest(JsonNode body) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static CompleteHandoverRequest fromJson(JsonNode body) {
        return new CompleteHandoverRequest(body);
    }
}
