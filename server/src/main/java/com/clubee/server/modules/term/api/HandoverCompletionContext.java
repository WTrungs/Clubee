package com.clubee.server.modules.term.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface HandoverCompletionContext {
    record Department(UUID id, String name, String description, boolean dropped) {}
    record Appointment(String role, UUID departmentId, UUID userId) {}
    record Inspection(int endingPositionCount, List<String> blockers) {}

    Inspection inspect(TermView from, List<Appointment> appointments, boolean replacingLead);
    void finishPositions(TermView from, UUID actorId, LocalDate today);
    void apply(TermView to, List<Department> plan, List<Appointment> appointments, UUID actorId);
}
