package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import java.util.UUID;

public record ActivityStatusCount(UUID activityId, AttendanceStatus status, long count) {
}
