package com.clubee.server.modules.org.dto;

import java.util.List;

public record RoleListResponse(List<RoleResponse> roles, List<String> missingTemplates, List<String> grantable,
		Authority authority, List<String> allowedActions, boolean seesAll) {
	public record Authority(Integer create, Integer edit, Integer delete) {
	}
}
