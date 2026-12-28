package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentAudit {
    static final String CLOSE = "CLOSE_RECRUITMENT";
    static final String EARLY_CLOSE = "EARLY_CLOSE_RECRUITMENT";
    private static final String CREATE = "CREATE_RECRUITMENT";
    private static final String UPDATE = "UPDATE_RECRUITMENT";
    private static final String FINALIZE = "FINALIZE_RECRUITMENT";
    private static final String CALL_RESERVE = "CALL_RESERVE";

    private final AuditTrail trail;

    void created(Recruitment row, UUID actorId, Map<String, Object> fields) {
        var after = new LinkedHashMap<>(fields);
        after.values().removeIf(value -> value == null || List.of().equals(value));
        record(row, actorId, CREATE, null, after, null);
    }

    void updated(Recruitment row, UUID actorId, Map<String, Object> before, Map<String, Object> after) {
        var changed = after.keySet().stream().filter(field -> !Objects.equals(before.get(field), after.get(field))).toList();
        record(row, actorId, UPDATE, only(before, changed), only(after, changed), null);
    }

    void closed(Recruitment row, UUID actorId, String action, String reason) {
        var before = new LinkedHashMap<String, Object>();
        before.put("closedAt", null);
        record(row, actorId, action, before, Map.of("closedAt", DateText.dateTime(row.getClosedAt())), reason);
    }

    void finalized(Recruitment row, UUID actorId, List<ApplicationStatus> decided) {
        var after = new LinkedHashMap<String, Object>();
        after.put("finalizedAt", DateText.dateTime(row.getFinalizedAt()));
        after.put("admitted", Collections.frequency(decided, ApplicationStatus.ADMITTED));
        after.put("reserve", Collections.frequency(decided, ApplicationStatus.RESERVE));
        after.put("notAdmitted", Collections.frequency(decided, ApplicationStatus.NOT_ADMITTED));
        after.put("responseDays", row.getResponseDays());
        record(row, actorId, FINALIZE, null, after, null);
    }

    void reserveCalled(Recruitment row, UUID actorId, String department) {
        record(row, actorId, CALL_RESERVE, null, Map.of("department", department), null);
    }

    void memberAdmitted(MembershipRecord member, String fullName, MemberStatus from, String reason) {
        trail.record(new AuditRecord(member.clubId(), member.accountId(), "CHANGE_MEMBER_STATUS", AuditObjectType.MEMBERSHIP, member.id().toString(),
            "Tư cách thành viên của " + fullName, from == null ? null : Map.of("status", from.name()), Map.of("status", member.status().name()), reason));
    }

    private static Map<String, Object> only(Map<String, Object> fields, List<String> names) {
        var kept = new LinkedHashMap<>(fields);
        kept.keySet().retainAll(names);
        return kept;
    }

    private void record(Recruitment row, UUID actorId, String action, Map<String, Object> before, Map<String, Object> after, String reason) {
        trail.record(new AuditRecord(row.getClubId(), actorId, action, AuditObjectType.RECRUITMENT, row.getId().toString(), row.getName(),
            before, after, reason));
    }
}
