package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.LocalDate;
import java.util.List;

public record HandoverCompletionPreview(int endingPositionCount, int grantedPositionCount,
    List<String> closingDepartments, List<String> newDepartments, List<RenamedDepartment> renamedDepartments,
    List<LeadReplacement> leadReplacements, LocalDate fromTermEndOn, LocalDate toTermStartOn) {
    public record RenamedDepartment(String from, String to) {}
    public record LeadReplacement(String eventName, PersonName from, PersonName to) {}
}
