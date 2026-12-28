package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RecruitmentApplicationRepository extends Repository<RecruitmentApplication, UUID> {
    RecruitmentApplication saveAndFlush(RecruitmentApplication application);
    Optional<RecruitmentApplication> findById(UUID id);
    Optional<RecruitmentApplication> findByClubIdAndRecruitmentIdAndId(UUID clubId, UUID recruitmentId, UUID id);
    Optional<RecruitmentApplication> findByRecruitmentIdAndAccountId(UUID recruitmentId, UUID accountId);
    Optional<RecruitmentApplication> findByIdAndAccountId(UUID id, UUID accountId);
    List<RecruitmentApplication> findByClubIdAndRecruitmentIdOrderBySubmittedAtAscIdAsc(UUID clubId, UUID recruitmentId);
    List<RecruitmentApplication> findByIdIn(Collection<UUID> ids);
    List<RecruitmentApplication> findByAccountIdOrderBySubmittedAtDescIdDesc(UUID accountId);
    List<RecruitmentApplication> findByClubIdAndAccountIdInOrderBySubmittedAtDescIdDesc(UUID clubId, Collection<UUID> accountIds);
    boolean existsByClubIdAndRecruitmentId(UUID clubId, UUID recruitmentId);

    @Query("select a.clubId from RecruitmentApplication a where a.id = :id and a.accountId = :accountId")
    Optional<UUID> findClubIdOfMine(UUID id, UUID accountId);

    @Query("""
        select new com.clubee.server.modules.recruitment.repository.ApplicationCount(a.recruitmentId, a.status, count(a))
        from RecruitmentApplication a where a.recruitmentId in :recruitmentIds group by a.recruitmentId, a.status
        """)
    List<ApplicationCount> countByStatus(Collection<UUID> recruitmentIds);

    @Query("""
        select new com.clubee.server.modules.recruitment.repository.ExpiredAdmission(a.clubId, a.id) from RecruitmentApplication a
        where a.status = com.clubee.server.modules.recruitment.entity.ApplicationStatus.ADMITTED and a.respondBy < :now order by a.respondBy, a.id
        """)
    List<ExpiredAdmission> findExpiredAdmissions(Instant now);
}
