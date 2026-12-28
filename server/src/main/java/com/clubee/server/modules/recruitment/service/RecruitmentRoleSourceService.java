package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.org.api.RecruitmentRoleSource;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class RecruitmentRoleSourceService implements RecruitmentRoleSource {
    private final RecruitmentRepository recruitments;
    private final RecruitmentJudgeRepository judges;

    @Override
    @Transactional(readOnly = true)
    public Optional<Scope> findScope(UUID clubId, UUID recruitmentId) {
        return recruitments.findByClubIdAndId(clubId, recruitmentId).map(row -> new Scope(row.getId(), row.getName(), row.getClosedAt() == null));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean assigned(UUID clubId, UUID recruitmentId, UUID accountId) {
        return findScope(clubId, recruitmentId).filter(Scope::open).isPresent()
            && judges.existsByClubIdAndRecruitmentIdAndAccountIdAndEndedAtIsNull(clubId, recruitmentId, accountId);
    }
}
