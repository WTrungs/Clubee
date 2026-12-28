package com.clubee.server.modules.notification.repository;

import com.clubee.server.modules.notification.entity.DeviceToken;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface DeviceTokenRepository extends Repository<DeviceToken, UUID> {

	/** Một mã ứng với một máy, nên máy đổi tài khoản thì mã chuyển sang tài khoản đang đăng nhập. */
	@Modifying
	@Query(value = """
		INSERT INTO notification_device_token (id, account_id, token, platform, created_at, updated_at, version)
		VALUES (:id, :accountId, :token, :platform, :now, :now, 0)
		ON CONFLICT (token) DO UPDATE SET account_id = excluded.account_id, platform = excluded.platform,
			updated_at = excluded.updated_at, version = notification_device_token.version + 1
		""", nativeQuery = true)
	void register(
		@Param("id") UUID id,
		@Param("accountId") UUID accountId,
		@Param("token") String token,
		@Param("platform") String platform,
		@Param("now") Instant now);

	List<DeviceToken> findByAccountId(UUID accountId);

}
