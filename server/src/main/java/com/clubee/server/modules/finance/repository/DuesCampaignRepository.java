package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.DuesCampaign;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DuesCampaignRepository extends Repository<DuesCampaign, UUID> {

	DuesCampaign saveAndFlush(DuesCampaign campaign);

	Optional<DuesCampaign> findByIdAndClubId(UUID id, UUID clubId);

	List<DuesCampaign> findByClubId(UUID clubId);

	List<DuesCampaign> findByIdIn(Collection<UUID> ids);

	List<DuesCampaign> findByClubIdAndDueOnBetween(UUID clubId, LocalDate from, LocalDate to);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from DuesCampaign c where c.id = :id and c.clubId = :clubId")
	Optional<DuesCampaign> lockByIdAndClubId(@Param("id") UUID id, @Param("clubId") UUID clubId);

}
