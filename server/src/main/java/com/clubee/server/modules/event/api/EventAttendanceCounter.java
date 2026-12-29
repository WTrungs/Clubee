package com.clubee.server.modules.event.api;

import java.util.UUID;

public interface EventAttendanceCounter {

	int countAttendees(UUID eventId);

}
