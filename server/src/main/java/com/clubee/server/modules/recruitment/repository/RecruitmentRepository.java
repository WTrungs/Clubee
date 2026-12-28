package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.Recruitment;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RecruitmentRepository extends Repository<Recruitment, UUID> {
    Recruitment saveAndFlush(Recruitment recruitment);
    Optional<Recruitment> findById(UUID id);
    Optional<Recruitment> findByClubIdAndId(UUID clubId, UUID id);
    List<Recruitment> findByIdIn(Collection<UUID> ids);
    List<Recruitment> findByClubIdOrderByOpensAtDesc(UUID clubId);

    @Query("select r.clubId from Recruitment r where r.id = :id")
    Optional<UUID> findClubIdById(UUID id);

    @Query("select r from Recruitment r where r.closedAt is null and r.opensAt <= :now and r.closesAt > :now order by r.closesAt, r.id")
    List<Recruitment> findOpen(Instant now);

    @Query("""
        select r from Recruitment r where r.clubId in :clubIds and r.closedAt is null and r.opensAt <= :now and r.closesAt > :now
        order by r.closesAt, r.id
        """)
    List<Recruitment> findOpenIn(Collection<UUID> clubIds, Instant now);
}
