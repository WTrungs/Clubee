package com.clubee.server.modules.term.api;

import java.util.List;
import java.util.UUID;

public interface TermPreparationContext {

	boolean canManage(UUID clubId, UUID accountId);

	List<PreparationDepartment> departments(UUID clubId);

	record PreparationDepartment(UUID id, String name, String description, boolean active, int memberCount) {
	}

}
