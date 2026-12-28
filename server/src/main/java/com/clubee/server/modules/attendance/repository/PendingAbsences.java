package com.clubee.server.modules.attendance.repository;

import java.util.UUID;

public record PendingAbsences(UUID sessionId, long total) {
}
