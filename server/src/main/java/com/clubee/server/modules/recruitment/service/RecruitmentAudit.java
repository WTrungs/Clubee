package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentAudit {
    static final String CLOSE = "CLOSE_RECRUITMENT";
    static final String EARLY_CLOSE = "EARLY_CLOSE_RECRUITMENT";

    private final AuditTrail trail;

    void closed(Recruitment row, UUID actorId, String action, String reason) {
        var before = new LinkedHashMap<String, Object>();
        before.put("closedAt", null);
        record(row, actorId, action, before, Map.of("closedAt", DateText.dateTime(row.getClosedAt())), reason);
    }

    private void record(Recruitment row, UUID actorId, String action, Map<String, Object> before, Map<String, Object> after, String reason) {
        trail.record(new AuditRecord(row.getClubId(), actorId, action, AuditObjectType.RECRUITMENT, row.getId().toString(), row.getName(),
            before, after, reason));
    }
}
