package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface InterviewSlotRepository extends Repository<InterviewSlot, UUID> {
    InterviewSlot saveAndFlush(InterviewSlot slot);
    Optional<InterviewSlot> findByRecruitmentIdAndId(UUID recruitmentId, UUID id);
    List<InterviewSlot> findByRecruitmentIdOrderByStartsAtAscIdAsc(UUID recruitmentId);
    List<InterviewSlot> findByRecruitmentIdAndRoundIdAndCancelledAtIsNullOrderByStartsAtAscIdAsc(UUID recruitmentId, UUID roundId);
    List<InterviewSlot> findByIdIn(Collection<UUID> ids);
}
