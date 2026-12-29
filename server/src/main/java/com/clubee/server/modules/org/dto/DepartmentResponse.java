package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.org.entity.DepartmentStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DepartmentResponse(UUID id, String name, String description, DepartmentStatus status, LocalDate closedOn,
		String closeReason, List<PositionResponse> leads, int memberCount, int openTaskCount, int overdueTaskCount,
		int dueSoonTaskCount, List<String> allowedActions, long version) {
}
