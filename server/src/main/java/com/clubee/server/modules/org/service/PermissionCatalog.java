package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.entity.ScopeType;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
class PermissionCatalog {

	record Definition(String code, String module, String action, String label, List<String> dependsOn,
		Set<ScopeType> scopes) {
		Definition {
			dependsOn = List.copyOf(dependsOn);
			scopes = Set.copyOf(scopes);
		}
	}

	record Validation(Set<String> unknownCodes, Set<String> invalidScopeCodes, Set<String> missingDependencies) {
		Validation {
			unknownCodes = Set.copyOf(unknownCodes);
			invalidScopeCodes = Set.copyOf(invalidScopeCodes);
			missingDependencies = Set.copyOf(missingDependencies);
		}

		boolean valid() {
			return unknownCodes.isEmpty() && invalidScopeCodes.isEmpty() && missingDependencies.isEmpty();
		}
	}

	private final Map<String, Definition> definitions;

	PermissionCatalog() {
		try (InputStream input = PermissionCatalog.class.getResourceAsStream("/permissionCatalog.json")) {
			if (input == null) {
				throw new IllegalStateException("Permission catalog is missing");
			}
			Definition[] entries = JsonMapper.builder().build().readValue(input, Definition[].class);
			definitions = Arrays.stream(entries).collect(Collectors.toUnmodifiableMap(Definition::code, Function.identity()));
		}
		catch (IOException ex) {
			throw new IllegalStateException("Cannot load permission catalog", ex);
		}
	}

	Optional<Definition> find(String code) {
		return Optional.ofNullable(definitions.get(code));
	}

	List<Definition> all() {
		return definitions.values().stream().sorted((a, b) -> a.code().compareTo(b.code())).toList();
	}

	Validation validate(Set<String> codes, ScopeType scope) {
		Objects.requireNonNull(codes);
		Objects.requireNonNull(scope);
		Set<String> unknown = new TreeSet<>();
		Set<String> invalidScope = new TreeSet<>();
		Set<String> missing = new TreeSet<>();
		for (String code : codes) {
			Definition definition = definitions.get(code);
			if (definition == null) {
				unknown.add(code);
				continue;
			}
			if (!definition.scopes().contains(scope)) {
				invalidScope.add(code);
			}
			for (String dependency : definition.dependsOn()) {
				if (!codes.contains(dependency)) {
					missing.add(dependency);
				}
			}
		}
		return new Validation(unknown, invalidScope, missing);
	}

}
