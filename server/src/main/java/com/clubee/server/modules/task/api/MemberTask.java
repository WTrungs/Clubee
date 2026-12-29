package com.clubee.server.modules.task.api;

import java.util.UUID;

public record MemberTask(UUID id, UUID clubId, String title, UUID ownerId, UUID assignerId) {
}
