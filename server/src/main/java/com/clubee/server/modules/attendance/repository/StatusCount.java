package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import java.util.UUID;

public record StatusCount(UUID accountId, AttendanceStatus status, long count) {
}
