package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.org.api.AuditEntry;
import com.clubee.server.modules.org.api.AuditLog;
import com.clubee.server.modules.org.api.RecruitmentPositionRecorder;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class RecruitmentLifecycle {
    private final RecruitmentPositionRecorder positions;
    private final RecruitmentJudgeRepository judges;
    private final RecruitmentRepository recruitments;
    private final Clock clock;
    private final ClubMutationLock locks;
    private final AuditLog audit;
    private final JsonMapper json;

    private record Closure(Instant closedAt, String reason) {
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void finish(Recruitment row, UUID actorId, String reason) {
        locks.acquire(row.getClubId());
        if (row.getClosedAt() != null) throw new BusinessException(ErrorCode.INVALID_TRANSITION);
        if (reason == null || reason.trim().length() < 5 || reason.trim().length() > 500) {
            throw new BusinessException(ErrorCode.VALIDATION);
        }
        positions.finish(row.getClubId(), actorId, row.getId(), reason);
        var now = Instant.now(clock);
        for (var judge : judges.findByClubIdAndRecruitmentId(row.getClubId(), row.getId())) {
            if (judge.getEndedAt() == null) {
                judge.finish(now);
                judges.saveAndFlush(judge);
            }
        }
        row.close(now, reason);
        recruitments.saveAndFlush(row);
        audit.record(new AuditEntry(row.getClubId(), actorId, "CLOSE_RECRUITMENT", "RECRUITMENT", row.getId(), reason,
            json.writeValueAsString(new Closure(null, null)), json.writeValueAsString(new Closure(now, reason.trim()))));
    }
}
