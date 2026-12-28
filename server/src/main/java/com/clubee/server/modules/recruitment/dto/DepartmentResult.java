package com.clubee.server.modules.recruitment.dto;

import java.util.UUID;

public record DepartmentResult(UUID departmentId, String departmentName, int quota, long pending, long accepted, long declined, long reserves,
        long freeSlots) {
}
