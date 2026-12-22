package com.clubee.server.modules.attendance.dto;

public record SessionSeatsResponse(int capacity, int taken, int waitlist) {
}
