package com.clubee.server.modules.attendance.dto;

import java.util.UUID;

public record AttendanceActivityRefResponse(String type, UUID id, String name) {
}
