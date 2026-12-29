package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface RecruitmentJudgeRepository extends Repository<RecruitmentJudge, UUID> {
    RecruitmentJudge saveAndFlush(RecruitmentJudge judge);
    List<RecruitmentJudge> findByClubIdAndRecruitmentId(UUID clubId, UUID recruitmentId);
    List<RecruitmentJudge> findByClubIdAndAccountIdAndEndedAtIsNull(UUID clubId, UUID accountId);
    boolean existsByClubIdAndRecruitmentIdAndAccountIdAndEndedAtIsNull(UUID clubId, UUID recruitmentId, UUID accountId);
}
