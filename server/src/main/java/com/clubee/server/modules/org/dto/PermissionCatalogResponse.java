package com.clubee.server.modules.org.dto;

import java.util.List;

public record PermissionCatalogResponse(List<Module> modules, List<Permission> permissions) {
	public record Module(String key, String label) {
	}
	public record Permission(String code, String module, String action, String label, List<String> dependsOn, List<String> scopes) {
	}
}
