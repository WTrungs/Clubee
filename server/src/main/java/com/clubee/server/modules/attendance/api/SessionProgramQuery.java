package com.clubee.server.modules.attendance.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface SessionProgramQuery {

	List<SessionProgram> unfinishedPrograms(UUID clubId, LocalDate startingBy);

}
