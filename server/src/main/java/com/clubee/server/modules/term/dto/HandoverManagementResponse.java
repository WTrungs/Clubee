package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.api.TermStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record HandoverManagementResponse(UUID id, Summary fromTerm, Summary toTerm, String status,
    List<Appointment> appointments, List<DepartmentOption> departmentOptions, List<String> allowedActions, long version) {
    public record Summary(UUID id, String name, LocalDate startOn, LocalDate endOn, TermStatus status) {
    }
    public record DepartmentOption(UUID id, String name) {
    }
    public record Appointment(UUID id, String role, DepartmentOption department, PersonName person,
        boolean eligible, String ineligibleReason) {
    }
    public record Candidate(PersonName person, DepartmentOption department) {
    }
}
