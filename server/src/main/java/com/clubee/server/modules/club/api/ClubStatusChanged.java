package com.clubee.server.modules.club.api;

import java.util.UUID;

public record ClubStatusChanged(UUID clubId, String clubName, String from, String to, String reason, UUID actorId) {

}
