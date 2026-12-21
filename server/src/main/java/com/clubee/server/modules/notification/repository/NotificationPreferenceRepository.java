package com.clubee.server.modules.notification.repository;

import com.clubee.server.modules.notification.entity.NotificationPreference;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface NotificationPreferenceRepository extends Repository<NotificationPreference, UUID> {

	NotificationPreference saveAndFlush(NotificationPreference preference);

	Optional<NotificationPreference> findByAccountId(UUID accountId);

	List<NotificationPreference> findByAccountIdIn(Collection<UUID> accountIds);

}
