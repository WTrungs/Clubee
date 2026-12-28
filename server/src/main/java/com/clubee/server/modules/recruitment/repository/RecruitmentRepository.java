package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.Recruitment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface RecruitmentRepository extends Repository<Recruitment, UUID> {
    Recruitment saveAndFlush(Recruitment recruitment);
    Optional<Recruitment> findByClubIdAndId(UUID clubId, UUID id);
    List<Recruitment> findByClubIdOrderByOpensAtDesc(UUID clubId);
}
