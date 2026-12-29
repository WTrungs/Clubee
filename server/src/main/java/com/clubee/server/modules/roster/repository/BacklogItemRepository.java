package com.clubee.server.modules.roster.repository;

import com.clubee.server.modules.roster.entity.BacklogItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface BacklogItemRepository extends Repository<BacklogItem, UUID> {

	BacklogItem saveAndFlush(BacklogItem item);

	Optional<BacklogItem> findByIdAndClubId(UUID id, UUID clubId);

	List<BacklogItem> findByClubId(UUID clubId);

	List<BacklogItem> findByMembershipId(UUID membershipId);

	List<BacklogItem> findByClubIdInAndResolutionActionIsNull(Collection<UUID> clubIds);

}
