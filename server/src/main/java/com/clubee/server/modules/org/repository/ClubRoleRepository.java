package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ClubRoleRepository extends Repository<ClubRole, UUID> {

	ClubRole saveAndFlush(ClubRole role);

	Optional<ClubRole> findByClubIdAndTemplateKeyAndArchivedAtIsNull(UUID clubId, PositionRole templateKey);

}
