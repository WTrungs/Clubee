package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReasonsTest {

	@Test
	void acceptsFiveToFiveHundredCharactersAfterTrimming() {
		assertThat(Reasons.require("  12345 ", "reason", "error.member.validation.reason")).isEqualTo("12345");
		assertThat(Reasons.require("a".repeat(500), "reason", "error.member.validation.reason")).hasSize(500);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "    1234    "})
	void refusesMissingOrShortReasons(String value) {
		assertThatThrownBy(() -> Reasons.require(value, "reason", "error.member.validation.reason"))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION));
	}

	@Test
	void refusesOverlongReasons() {
		assertThatThrownBy(() -> Reasons.require("a".repeat(501), "reason", "error.member.validation.reason"))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	void optionalReasonsMayBeEmptyButNeverCut() {
		assertThat(Reasons.optional("  ", "reason", "error.member.validation.reasonLength")).isNull();
		assertThat(Reasons.optional(" ok ", "reason", "error.member.validation.reasonLength")).isEqualTo("ok");
		assertThatThrownBy(() -> Reasons.optional("a".repeat(501), "reason", "error.member.validation.reasonLength"))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	void fittedTextNeverSplitsASurrogatePair() {
		assertThat(Reasons.fitted("ngắn")).isEqualTo("ngắn");
		assertThat(Reasons.fitted("a".repeat(501))).hasSize(500).endsWith("a…");
		assertThat(Reasons.fitted("a".repeat(498) + "🎵🎵")).hasSize(499).endsWith("a…");
	}

}
