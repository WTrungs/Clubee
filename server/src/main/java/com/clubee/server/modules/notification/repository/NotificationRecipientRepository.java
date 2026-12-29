package com.clubee.server.modules.notification.repository;

import com.clubee.server.modules.notification.entity.NotificationRecipient;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface NotificationRecipientRepository extends Repository<NotificationRecipient, UUID> {

	NotificationRecipient saveAndFlush(NotificationRecipient recipient);

	List<NotificationRecipient> saveAll(Iterable<NotificationRecipient> recipients);

	List<NotificationRecipient> findByAccountId(UUID accountId);

	Optional<NotificationRecipient> findByNotificationIdAndAccountId(UUID notificationId, UUID accountId);

	List<NotificationRecipient> findByNotificationId(UUID notificationId);

	List<NotificationRecipient> findByNotificationIdIn(Collection<UUID> notificationIds);

	long countByAccountIdAndReadAtIsNull(UUID accountId);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
		update NotificationRecipient recipient set recipient.readAt = :at
		where recipient.accountId = :accountId and recipient.readAt is null
		""")
	int markAllRead(@Param("accountId") UUID accountId, @Param("at") Instant at);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update NotificationRecipient recipient set recipient.readAt = :at where recipient.id = :id and recipient.readAt is null")
	int markRead(@Param("id") UUID id, @Param("at") Instant at);

}
