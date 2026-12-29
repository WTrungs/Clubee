package com.clubee.server;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

	private final ApplicationModules modules = ApplicationModules.of(ServerApplication.class);

	@Test
	void verifiesModularStructure() {
		modules.verify();
	}

}
