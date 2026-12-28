package com.clubee.server.modules.member.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipBlockerSource.Blocker;
import com.clubee.server.modules.member.api.MembershipOrgContext.Department;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class MembershipResponses {
    private MembershipResponses() {}

    public record Leave(UUID id, UUID membershipId, PersonName member, Department department, String reason, String status,
            Instant createdAt, PersonName decidedBy, Instant decidedAt, String decisionNote, List<String> blockers,
            List<String> allowedActions, long version, boolean actionRequired) {}
    public record Mine(UUID membershipId, MemberStatus status, Department department, LocalDate joinedOn,
            Leave leaveRequest, List<String> leaveBlockers, List<Blocker> resignBlockers, List<String> allowedActions, long version) {}
    public record StatusChange(Instant at, PersonName actor, MemberStatus fromStatus, MemberStatus toStatus, String reason) {}
    public record Contact(String email, String phone) {}
    public record Past(UUID membershipId, LocalDate joinedOn, LocalDate leftOn, String exitKind, String reason, String departmentName) {}
    public record Detail(UUID membershipId, PersonName person, MemberStatus status, Department department,
            List<String> positionTitles, String displayTitle, LocalDate joinedOn, Contact contact, String studentId,
            String facultyName, String className, LocalDate leftOn, String exitKind, String leaveReason, String internalNote,
            List<?> infoHistory, List<StatusChange> history, List<Past> pastMemberships, List<?> departmentHistory,
            Integer backlogCount, List<String> allowedActions, long version) {}
}
