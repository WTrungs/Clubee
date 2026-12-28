package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.term.api.HandoverAppointees;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeaveRulesTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final LocalDate TODAY = LocalDate.of(2026, 5, 10);

	private final StandingPositions positions = mock(StandingPositions.class);

	private final HandoverAppointees appointees = mock(HandoverAppointees.class);

	private final LeaveRules rules = new LeaveRules(positions, appointees,
		Clock.fixed(Instant.parse("2026-05-10T03:00:00Z"), ClockConfig.ZONE));

	private final MembershipRecord member = new MembershipRecord(UUID.randomUUID(), CLUB, PERSON, MemberStatus.ACTIVE,
		TODAY.minusDays(90), null, null, "", Instant.EPOCH, null, null, null, null, null, 0);

	@Test
	void namesOpenPositionsIncludingFutureOnes() {
		when(positions.findOpen(CLUB)).thenReturn(List.of(position(PERSON, "Thủ quỹ", TODAY),
			position(PERSON, "Trưởng ban Hậu cần", TODAY.plusDays(3)), position(UUID.randomUUID(), "Chủ nhiệm", TODAY)));

		assertThat(rules.blockersOf(member)).containsExactly(
			"Đang giữ chức vụ thường trực: Thủ quỹ, Trưởng ban Hậu cần (chưa hiệu lực). Cần thu hồi chức vụ trước.");
		assertThatThrownBy(() -> rules.requireFree(member, "Trần Văn Mẫu")).isInstanceOfSatisfying(
			BusinessException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.HOLDS_STANDING_POSITION));
	}

	@Test
	void keepsPeopleElectedForTheNextTerm() {
		when(appointees.includes(CLUB, PERSON)).thenReturn(true);

		assertThat(rules.blockersOf(member)).containsExactly("Có tên trong kết quả bầu của nhiệm kỳ mới.");
		assertThatThrownBy(() -> rules.requireFree(member, "Trần Văn Mẫu")).isInstanceOfSatisfying(
			BusinessException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.HANDOVER_APPOINTEE));
	}

	@Test
	void letsEveryoneElseGo() {
		assertThat(rules.blockersOf(member)).isEmpty();
		assertThatCode(() -> rules.requireFree(member, "Trần Văn Mẫu")).doesNotThrowAnyException();
	}

	private static StandingPosition position(UUID holder, String title, LocalDate startOn) {
		return new StandingPosition(UUID.randomUUID(), holder, PositionRole.TREASURER, title, null, startOn, true);
	}

}
