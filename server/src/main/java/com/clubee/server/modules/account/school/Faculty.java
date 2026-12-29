package com.clubee.server.modules.account.school;

import java.util.List;

public record Faculty(String id, String name, List<String> classes) {

	public Faculty {
		classes = List.copyOf(classes);
	}

}
