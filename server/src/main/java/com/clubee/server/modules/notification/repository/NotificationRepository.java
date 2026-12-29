package com.clubee.server.modules.notification.repository;

import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationKind;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface NotificationRepository extends Repository<Notification, UUID> {

	Notification saveAndFlush(Notification notification);

	Optional<Notification> findById(UUID id);

	boolean existsByClubIdAndTitle(UUID clubId, String title);

	Optional<Notification> findByIdAndClubIdAndKind(UUID id, UUID clubId, NotificationKind kind);

	List<Notification> findByIdIn(Collection<UUID> ids);

	List<Notification> findBySenderIdAndKindAndClubIdInOrderByCreatedAtDescIdDesc(UUID senderId, NotificationKind kind,
		Collection<UUID> clubIds);

}
