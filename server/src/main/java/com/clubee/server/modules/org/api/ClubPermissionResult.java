package com.clubee.server.modules.org.api;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record ClubPermissionResult(Status status, Map<String, Set<UUID>> roleIdsByPermission) {

	public enum Status {
		RESOLVED, NO_CURRENT_TERM, INCONSISTENT_DATA
	}

	public ClubPermissionResult {
		Objects.requireNonNull(status);
		roleIdsByPermission = roleIdsByPermission.entrySet().stream()
			.collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> Set.copyOf(entry.getValue())));
		if (status != Status.RESOLVED && !roleIdsByPermission.isEmpty()) {
			throw new IllegalArgumentException("Unresolved results cannot contain permissions");
		}
	}

}
