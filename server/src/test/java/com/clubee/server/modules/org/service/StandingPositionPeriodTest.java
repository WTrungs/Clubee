package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StandingPositionPeriodTest {
	private final UUID club = UUID.randomUUID();
	private final UUID termId = UUID.randomUUID();
	private final LocalDate start = LocalDate.of(2026, 1, 1);
	private final LocalDate end = LocalDate.of(2026, 12, 31);

	@Test
	void retainsRightsAfterDeadlineUntilCurrentTermCloses() {
		var position = position(end);
		for (var status : new TermStatus[] {TermStatus.RUNNING, TermStatus.HANDING_OVER}) {
			assertThat(StandingPositionPeriod.effective(position, term(status), end.plusDays(20))).isTrue();
		}
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.CLOSED), end)).isFalse();
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.PREPARING), start)).isFalse();
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.RUNNING), start.minusDays(1))).isFalse();
	}

	@Test
	void scheduledRevocationEndsOnInclusiveDateAndNeverExtendsPastTerm() {
		var position = position(end);
		position.revoke(start.plusDays(10), Instant.parse("2026-01-01T00:00:00Z"), "Bàn giao");
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.RUNNING), start.plusDays(10))).isTrue();
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.RUNNING), start.plusDays(11))).isFalse();
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.RUNNING), end.plusDays(1))).isFalse();
	}

	@Test
	void earlyExpiryDoesNotContinueDuringOverdueTerm() {
		var position = position(end.minusDays(1));
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.RUNNING), end)).isFalse();
	}

	@Test
	void rejectsUnknownOrMismatchedTermAndKeepsTermImmutable() {
		var position = position(end);
		assertThat(StandingPositionPeriod.consistent(position,
			new TermView(UUID.randomUUID(), club, "Khác", start, end, TermStatus.RUNNING))).isFalse();
		assertThat(StandingPositionPeriod.consistent(position,
			new TermView(termId, UUID.randomUUID(), "Khác", start, end, TermStatus.RUNNING))).isFalse();
		assertThatThrownBy(() -> position.bindTerm(UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void canCancelUpcomingPositionButCannotRevokeTwiceOrExtendIt() {
		var position = position(end);
		assertThatThrownBy(() -> position.revoke(end.plusDays(1), Instant.now(), "Sai ngày"))
			.isInstanceOf(IllegalArgumentException.class);
		position.revoke(start.minusDays(1), Instant.now(), "Hủy chức vụ sắp tới");
		assertThat(StandingPositionPeriod.effective(position, term(TermStatus.RUNNING), start)).isFalse();
		assertThatThrownBy(() -> position.revoke(start, Instant.now(), "Lần hai"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private PositionAssignment position(LocalDate until) {
		var result = PositionAssignment.clubPosition(club, UUID.randomUUID(), PositionRole.PRESIDENT,
			start, until, UUID.randomUUID(), UUID.randomUUID());
		result.bindTerm(termId);
		return result;
	}

	private TermView term(TermStatus status) {
		return new TermView(termId, club, "Nhiệm kỳ", start, end, status);
	}
}
