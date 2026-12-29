package com.clubee.server.modules.event.api;

import java.util.List;
import java.util.UUID;

public interface EventProgramQuery {

	List<EventProgram> approvedPrograms(UUID clubId);

}
