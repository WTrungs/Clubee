package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PermissionCatalogTest {

	private final PermissionCatalog catalog = new PermissionCatalog();

	@Test
	void catalogContainsCompleteDefinitionsAndValidDependencies() {
		assertThat(catalog.all()).hasSize(107);
		for (PermissionCatalog.Definition definition : catalog.all()) {
			assertThat(definition.code()).startsWith(definition.module() + "-");
			assertThat(definition.action()).isIn("VIEW", "CREATE", "EDIT", "DELETE", "APPROVE");
			assertThat(definition.label()).isNotBlank();
			assertThat(definition.scopes()).isNotEmpty();
			for (String dependency : definition.dependsOn()) {
				assertThat(catalog.find(dependency)).isPresent();
			}
		}
		assertThat(catalog.find("UNKNOWN-01")).isEmpty();
	}

	@Test
	void validationReportsUnknownCodesScopesAndDependencies() {
		var result = catalog.validate(Set.of("ORG-06", "TASK-02", "UNKNOWN-01"), ScopeType.DEPARTMENT);

		assertThat(result.valid()).isFalse();
		assertThat(result.unknownCodes()).containsExactly("UNKNOWN-01");
		assertThat(result.invalidScopeCodes()).containsExactly("ORG-06");
		assertThat(result.missingDependencies()).containsExactlyInAnyOrder("ORG-04", "TASK-01");
	}

	@Test
	void validatesDependenciesAcrossMultipleLevels() {
		assertThat(catalog.validate(Set.of("REC-08", "REC-07"), ScopeType.CLUB).missingDependencies())
			.containsExactly("REC-04");
		assertThat(catalog.validate(Set.of("REC-08", "REC-07", "REC-04"), ScopeType.CLUB).missingDependencies())
			.containsExactly("REC-01");
		assertThat(catalog.validate(Set.of("REC-08", "REC-07", "REC-04", "REC-01"), ScopeType.CLUB).valid())
			.isTrue();
		assertThat(catalog.validate(Set.of(), ScopeType.EVENT).valid()).isTrue();
	}

	@Test
	void defaultPresidentCannotRecordLedger() {
		var president = RoleTemplates.ALL.stream().filter(role -> role.key() == PositionRole.PRESIDENT).findFirst().orElseThrow();
		assertThat(president.permissions()).doesNotContain("FIN-02", "FIN-03");
	}

}
