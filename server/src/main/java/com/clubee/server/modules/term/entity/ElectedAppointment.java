package com.clubee.server.modules.term.entity;

import java.util.UUID;

public record ElectedAppointment(UUID id, String role, UUID departmentId, UUID userId) {
}
