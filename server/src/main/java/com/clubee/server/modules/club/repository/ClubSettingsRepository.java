package com.clubee.server.modules.club.repository;

import com.clubee.server.modules.club.entity.ClubSettings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ClubSettingsRepository extends Repository<ClubSettings, UUID> {

	ClubSettings saveAndFlush(ClubSettings settings);

	Optional<ClubSettings> findByClubId(UUID clubId);

}
