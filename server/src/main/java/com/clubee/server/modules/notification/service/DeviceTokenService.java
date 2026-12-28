package com.clubee.server.modules.notification.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.notification.dto.DeviceTokenResponse;
import com.clubee.server.modules.notification.dto.RegisterDeviceTokenRequest;
import com.clubee.server.modules.notification.entity.DevicePlatform;
import com.clubee.server.modules.notification.entity.DeviceToken;
import com.clubee.server.modules.notification.repository.DeviceTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeviceTokenService {

	private final DeviceTokenRepository repository;

	private final Clock clock;

	@Transactional
	public DeviceTokenResponse register(UUID accountId, String sessionId, RegisterDeviceTokenRequest request) {
		String token = request.token() == null ? "" : request.token().strip();
		if (token.isEmpty() || token.length() > DeviceToken.TOKEN_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withFieldError("token", "validation.notification.deviceToken");
		}
		if (!DevicePlatform.ANDROID.name().equals(request.platform())) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withFieldError("platform", "validation.notification.devicePlatform");
		}
		int saved = repository.register(UUID.randomUUID(), accountId, sessionId, token, request.platform(),
			Instant.now(clock));
		if (saved == 0) {
			throw new BusinessException(ErrorCode.UNAUTHENTICATED);
		}
		return new DeviceTokenResponse(true);
	}

}
