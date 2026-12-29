package com.clubee.server.modules.attendance.dto;

import java.util.UUID;

public record SessionScopeResponse(String type, UUID departmentId, String departmentName) {
}
