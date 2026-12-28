package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ScopeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RolePeriodTest {
	private final LocalDate day = LocalDate.of(2026, 12, 28);
	private final ClubRole role = ClubRole.custom(UUID.randomUUID(), "Advisor", 3, ScopeType.CLUB, "blue", UUID.randomUUID());

	@Test
	void unboundedAndOneSidedWindowsHaveInclusiveLimits() {
		assertThat(role.effectiveOn(day)).isTrue();
		role.configurePeriod(day, null);
		assertThat(role.effectiveOn(day.minusDays(1))).isFalse();
		assertThat(role.effectiveOn(day)).isTrue();
		role.configurePeriod(null, day);
		assertThat(role.effectiveOn(day)).isTrue();
		assertThat(role.effectiveOn(day.plusDays(1))).isFalse();
		role.configurePeriod(day, day);
		assertThat(role.effectiveOn(day)).isTrue();
	}

	@Test
	void rejectsReversedDatesAndArchivedRoleNeverBecomesEffective() {
		assertThatThrownBy(() -> RolePeriod.validate(day, day.minusDays(1)))
			.isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		role.archive(Instant.now());
		role.configurePeriod(null, null);
		assertThat(role.effectiveOn(day)).isFalse();
	}

	@Test
	void lastDayEndsAtVietnamMidnight() {
		role.configurePeriod(null, day);
		assertThat(role.effectiveOn(Instant.parse("2026-12-28T16:59:59Z").atZone(ClockConfig.ZONE).toLocalDate())).isTrue();
		assertThat(role.effectiveOn(Instant.parse("2026-12-28T17:00:00Z").atZone(ClockConfig.ZONE).toLocalDate())).isFalse();
	}
}
