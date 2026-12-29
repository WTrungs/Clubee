package com.clubee.server.modules.event.repository;

import java.util.UUID;

public record EventSeatCount(UUID eventId, long taken) {

}
