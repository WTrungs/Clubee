package com.clubee.server.modules.notification.repository;

import com.clubee.server.modules.notification.entity.DeviceToken;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DeviceTokenRepository extends Repository<DeviceToken, UUID> {

	/** Một mã ứng với một máy, nên máy đổi tài khoản thì mã chuyển sang tài khoản đang đăng nhập. */
	@Modifying
	@Query(value = """
		INSERT INTO notification_device_token (id, account_id, session_primary_id, token, platform, created_at, updated_at,
			version)
		SELECT :id, :accountId, session.primary_id, :token, :platform, :now, :now, 0
		FROM spring_session session
		WHERE session.session_id = CAST(:sessionId AS CHAR(36))
		FOR KEY SHARE OF session
		ON CONFLICT (token) DO UPDATE SET account_id = excluded.account_id,
			session_primary_id = excluded.session_primary_id, platform = excluded.platform,
			updated_at = excluded.updated_at, version = notification_device_token.version + 1
		""", nativeQuery = true)
	int register(
		@Param("id") UUID id,
		@Param("accountId") UUID accountId,
		@Param("sessionId") String sessionId,
		@Param("token") String token,
		@Param("platform") String platform,
		@Param("now") Instant now);

	Optional<DeviceToken> findById(UUID id);

	@Query("SELECT DISTINCT device.accountId FROM DeviceToken device WHERE device.accountId IN :accountIds")
	List<UUID> findAccountIdsWithDevice(@Param("accountIds") Collection<UUID> accountIds);

	@Modifying
	@Query("DELETE FROM DeviceToken device WHERE device.id = :id")
	void deleteById(@Param("id") UUID id);

}
