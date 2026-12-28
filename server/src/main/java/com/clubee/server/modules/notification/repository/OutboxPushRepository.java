package com.clubee.server.modules.notification.repository;

import com.clubee.server.modules.notification.entity.OutboxPush;
import com.clubee.server.modules.notification.entity.PushStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface OutboxPushRepository extends Repository<OutboxPush, UUID> {

	OutboxPush save(OutboxPush push);

	boolean existsByStatusAndNextAttemptAtLessThanEqual(PushStatus status, Instant now);

	@Modifying
	@Query(value = """
		INSERT INTO push_outbox (id, notification_id, account_id, device_token_id, status, attempts, next_attempt_at,
			created_at, updated_at, version)
		SELECT gen_random_uuid(), :notificationId, device.account_id, device.id, 'PENDING', 0, :now, :now, :now, 0
		FROM notification_device_token device
		WHERE device.account_id IN (:accountIds)
		FOR KEY SHARE OF device SKIP LOCKED
		""", nativeQuery = true)
	void enqueue(
		@Param("notificationId") UUID notificationId,
		@Param("accountIds") Collection<UUID> accountIds,
		@Param("now") Instant now);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
	Optional<OutboxPush> findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(PushStatus status, Instant now);

}
