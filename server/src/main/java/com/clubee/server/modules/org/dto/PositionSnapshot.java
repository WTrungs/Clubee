package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;

public record PositionSnapshot(PositionResponse.RoleRef role, PositionResponse.Scope scope, PersonName holder,
		PersonName assignedBy) {
}
