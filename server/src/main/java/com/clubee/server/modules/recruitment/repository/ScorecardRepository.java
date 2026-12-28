package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.Scorecard;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ScorecardRepository extends Repository<Scorecard, UUID> {
    Scorecard saveAndFlush(Scorecard scorecard);
    Optional<Scorecard> findByApplicationIdAndRoundIdAndJudgeId(UUID applicationId, UUID roundId, UUID judgeId);
    List<Scorecard> findByRecruitmentIdAndJudgeId(UUID recruitmentId, UUID judgeId);
    List<Scorecard> findByRecruitmentIdAndApplicationId(UUID recruitmentId, UUID applicationId);
    boolean existsByRecruitmentIdAndSubmittedAtIsNotNull(UUID recruitmentId);
}
