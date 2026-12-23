package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;

public record StatusCount(AttendanceStatus status, long count) {
}
