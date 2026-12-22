package com.clubee.server.modules.attendance.dto;

import java.util.UUID;

public record SessionScopeOptionResponse(String type, UUID departmentId, String name) {
}
