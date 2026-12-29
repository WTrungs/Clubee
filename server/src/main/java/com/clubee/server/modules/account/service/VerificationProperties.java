package com.clubee.server.modules.account.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("clubee.account.verification")
record VerificationProperties(Duration linkLifetime, Duration resendInterval) {

	VerificationProperties {
		if (linkLifetime == null || linkLifetime.compareTo(Duration.ofMinutes(1)) < 0) {
			throw new IllegalArgumentException("VERIFICATION_LINK_LIFETIME must be at least 1m");
		}
		if (resendInterval == null || resendInterval.isNegative()) {
			throw new IllegalArgumentException("VERIFICATION_RESEND_INTERVAL must not be empty or negative");
		}
	}

}
