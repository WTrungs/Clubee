package com.clubee.server.modules.notification.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "notification_device_token")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceToken extends BaseEntity {

	public static final int TOKEN_MAX = 4096;

	@Column(name = "account_id", nullable = false)
	private UUID accountId;

	@Column(nullable = false, length = TOKEN_MAX, updatable = false)
	private String token;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DevicePlatform platform;

}
