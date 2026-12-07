package com.clubee.server.modules.club.repository;

import com.clubee.server.modules.club.entity.ClubStatusChange;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ClubStatusChangeRepository extends Repository<ClubStatusChange, UUID> {

	ClubStatusChange saveAndFlush(ClubStatusChange change);

	Optional<ClubStatusChange> findFirstByClubIdOrderByCreatedAtDesc(UUID clubId);

}
