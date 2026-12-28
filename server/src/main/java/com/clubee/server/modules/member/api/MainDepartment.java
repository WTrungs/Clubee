package com.clubee.server.modules.member.api;

import java.util.Objects;
import java.util.UUID;

public record MainDepartment(UUID id, String name) {

	public MainDepartment {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
	}

}
