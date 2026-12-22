package com.clubee.server.modules.task.dto;

import java.util.UUID;

public record TaskScopeRef(String type, UUID id, String name, UUID eventId, String eventName) {

}
