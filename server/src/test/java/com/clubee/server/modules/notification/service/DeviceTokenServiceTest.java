package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.notification.dto.RegisterDeviceTokenRequest;
import com.clubee.server.modules.notification.entity.DeviceToken;
import com.clubee.server.modules.notification.repository.DeviceTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-20T03:00:00Z");

	private static final UUID ACCOUNT_ID = UUID.randomUUID();

	@Mock
	private DeviceTokenRepository repository;

	private DeviceTokenService service;

	@BeforeEach
	void setUp() {
		service = new DeviceTokenService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
	}

	@Test
	void savesTrimmedTokenForTheSignedInAccount() {
		assertThat(service.register(ACCOUNT_ID, new RegisterDeviceTokenRequest(" fcm:abc ", "ANDROID")).registered())
			.isTrue();

		verify(repository).register(any(UUID.class), eq(ACCOUNT_ID), eq("fcm:abc"), eq("ANDROID"), eq(NOW));
	}

	@ParameterizedTest
	@MethodSource("invalidRequests")
	void rejectsInvalidRequests(RegisterDeviceTokenRequest request) {
		assertThatExceptionOfType(BusinessException.class)
			.isThrownBy(() -> service.register(ACCOUNT_ID, request))
			.satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION));

		verifyNoInteractions(repository);
	}

	private static Stream<RegisterDeviceTokenRequest> invalidRequests() {
		return Stream.of(new RegisterDeviceTokenRequest(null, "ANDROID"), new RegisterDeviceTokenRequest("  ", "ANDROID"),
			new RegisterDeviceTokenRequest("x".repeat(DeviceToken.TOKEN_MAX + 1), "ANDROID"),
			new RegisterDeviceTokenRequest("fcm:abc", null), new RegisterDeviceTokenRequest("fcm:abc", "IOS"));
	}

}
