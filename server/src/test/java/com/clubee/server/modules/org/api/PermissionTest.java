package com.clubee.server.modules.org.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PermissionTest {

	@Test
	void catalogHasEveryCodeOnceAndMatchesWebCounts() {
		assertThat(Permission.values()).hasSize(107);
		assertThat(Arrays.stream(Permission.values()).map(Permission::code).distinct()).hasSize(107);
		Map<String, Long> perModule = Arrays.stream(Permission.values())
			.collect(Collectors.groupingBy(Permission::module, Collectors.counting()));
		assertThat(perModule).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(Map.entry("CLB", 7L),
			Map.entry("MEM", 12L), Map.entry("ORG", 12L), Map.entry("TERM", 6L), Map.entry("REC", 8L),
			Map.entry("ATT", 8L), Map.entry("EVT", 13L), Map.entry("TASK", 7L), Map.entry("FIN", 15L),
			Map.entry("AST", 5L), Map.entry("DOC", 4L), Map.entry("NOT", 2L), Map.entry("KPI", 4L),
			Map.entry("RPT", 4L)));
	}

	@Test
	void codeAndEnumNameStayInStep() {
		for (Permission permission : Permission.values()) {
			assertThat(permission.name()).isEqualTo(permission.code().replace('-', '_'));
			assertThat(Permission.fromCode(permission.code())).contains(permission);
		}
		assertThat(Permission.fromCode("FIN-99")).isEmpty();
	}

	@Test
	void financeEntriesKeepScopesAndDependencies() {
		assertThat(Permission.FIN_01.scopes()).containsExactlyInAnyOrder(AccessScope.Kind.CLUB,
			AccessScope.Kind.DEPARTMENT, AccessScope.Kind.EVENT);
		assertThat(Permission.FIN_15.scopes()).containsExactlyInAnyOrder(AccessScope.Kind.CLUB, AccessScope.Kind.EVENT);
		assertThat(Permission.FIN_03.dependsOn()).containsExactly(Permission.FIN_15);
		assertThat(Permission.FIN_10.dependsOn()).containsExactly(Permission.FIN_14);
		assertThat(Permission.FIN_02.dependsOn()).isEmpty();
		assertThat(Permission.FIN_04.action()).isEqualTo(Permission.Action.APPROVE);
		assertThat(Permission.TASK_01.scopes()).hasSize(4);
	}

	@Test
	void everyDependencyPointsInsideCatalog() {
		for (Permission permission : Permission.values()) {
			assertThat(permission.dependsOn()).doesNotContainNull().doesNotContain(permission);
		}
	}

}
