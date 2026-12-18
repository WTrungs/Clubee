package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VerificationPropertiesTest {

	@ParameterizedTest
	@CsvSource(nullValues = "-", value = {"-, PT15M", "PT30S, PT15M", "PT24H, -", "PT24H, PT-1M"})
	void rejectsEmptyOrUnusableDurations(Duration linkLifetime, Duration resendInterval) {
		assertThatThrownBy(() -> new VerificationProperties(linkLifetime, resendInterval))
			.isInstanceOf(IllegalArgumentException.class);
	}

}
