package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.LoanProgramType;
import com.clubee.server.modules.asset.service.LoanSchedule.PendingPlan;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class LoanScheduleTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

	private static final Instant REQUESTED_AT = Instant.parse("2026-12-01T01:00:00Z");

	@Test
	void takesTheBusiestDayOfTheRangeInsteadOfAddingEveryLoan() {
		AssetLoan first = held(2, day(10), day(11));
		AssetLoan second = held(1, day(12), day(14));

		LoanSchedule schedule = schedule(3, first, second);

		assertThat(schedule.availableBetween(day(9), day(15))).isEqualTo(1);
		assertThat(schedule.availableBetween(day(12), day(13))).isEqualTo(2);
		assertThat(schedule.availableBetween(day(1), day(9))).isEqualTo(3);
		LoanSchedule crowded = schedule(3, first, second, held(1, day(11), day(12)));
		assertThat(crowded.availableBetween(day(10), day(14))).isZero();
	}

	@Test
	void countsBothEndsOfALoanAsBusyDays() {
		LoanSchedule schedule = schedule(1, held(1, day(10), day(12)));

		assertThat(schedule.availableBetween(day(8), day(9))).isEqualTo(1);
		assertThat(schedule.availableBetween(day(8), day(10))).isZero();
		assertThat(schedule.availableBetween(day(12), day(13))).isZero();
		assertThat(schedule.availableBetween(day(13), day(14))).isEqualTo(1);
	}

	@Test
	void keepsAnOverdueLoanBusyUntilItIsReturned() {
		AssetLoan late = held(1, LocalDate.of(2026, 11, 20), day(1));

		LoanSchedule schedule = schedule(2, late);
		assertThat(schedule.availableBetween(LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 12))).isEqualTo(1);
	}

	@Test
	void separatesWhatIsOutTodayFromWhatIsPromisedForLater() {
		AssetLoan outToday = held(1, day(4), day(6));
		AssetLoan later = held(2, day(20), day(21));

		LoanSchedule schedule = schedule(4, outToday, later, pending(4, day(5), day(5)));

		assertThat(schedule.onLoan()).isEqualTo(1);
		assertThat(schedule.available()).isEqualTo(3);
		assertThat(schedule.committed()).isEqualTo(2);
		assertThat(schedule.incidentRoom()).isEqualTo(2);
	}

	@Test
	void neverReportsANegativeAmount() {
		LoanSchedule schedule = schedule(1, held(3, day(4), day(6)));

		assertThat(schedule.available()).isZero();
		assertThat(schedule.incidentRoom()).isZero();
		assertThat(schedule(0).committed()).isZero();
	}

	@Test
	void ranksProgramsFirstThenEarlierBorrowDays() {
		AssetLoan personalEarly = pending(1, day(9), day(11));
		AssetLoan program = forProgram(pending(2, day(10), day(10)));
		AssetLoan personalLate = pending(1, day(20), day(21));
		LoanSchedule schedule = schedule(2, personalLate, personalEarly, program);

		Map<UUID, PendingPlan> plans = schedule.pendingPlans();

		assertThat(plans.get(program.getId())).isEqualTo(new PendingPlan(1, 3, true, List.of()));
		assertThat(plans.get(personalEarly.getId())).isEqualTo(new PendingPlan(2, 3, false, List.of(program)));
		assertThat(plans.get(personalLate.getId())).isEqualTo(new PendingPlan(3, 3, true, List.of()));
		assertThat(schedule.approvalConflicts(personalEarly)).containsExactly(program);
		assertThat(schedule.approvalConflicts(personalLate)).isEmpty();
		assertThat(schedule.approvalConflicts(program)).isEmpty();
	}

	@Test
	void breaksATieByTheEarlierRequest() {
		AssetLoan sentLater = pending(1, day(10), day(12), REQUESTED_AT.plusSeconds(60));
		AssetLoan sentFirst = pending(1, day(10), day(12), REQUESTED_AT);

		Map<UUID, PendingPlan> plans = schedule(1, sentLater, sentFirst).pendingPlans();

		assertThat(plans.get(sentFirst.getId()).rank()).isEqualTo(1);
		assertThat(plans.get(sentLater.getId())).isEqualTo(new PendingPlan(2, 2, false, List.of(sentFirst)));
	}

	@Test
	void ignoresAHigherRequestThatWasAlreadyShort() {
		AssetLoan taken = held(1, day(10), day(12));
		AssetLoan program = forProgram(pending(1, day(10), day(12)));
		AssetLoan personal = pending(1, day(13), day(14));
		LoanSchedule schedule = schedule(1, taken, program, personal);

		assertThat(schedule.pendingPlans().get(program.getId()).blockers()).containsExactly(taken);
		assertThat(schedule.approvalConflicts(personal)).isEmpty();
	}

	@Test
	void hasNoConflictsForALoanThatIsNoLongerPending() {
		assertThat(schedule(1, pending(1, day(10), day(12))).approvalConflicts(pending(1, day(10), day(12)))).isEmpty();
	}

	private static LoanSchedule schedule(int good, AssetLoan... loans) {
		return new LoanSchedule(good, List.of(loans), TODAY);
	}

	private static AssetLoan held(int quantity, LocalDate borrowOn, LocalDate dueOn) {
		AssetLoan loan = pending(quantity, borrowOn, dueOn);
		loan.approve(UUID.randomUUID(), REQUESTED_AT);
		return loan;
	}

	private static AssetLoan pending(int quantity, LocalDate borrowOn, LocalDate dueOn) {
		return pending(quantity, borrowOn, dueOn, REQUESTED_AT);
	}

	private static AssetLoan pending(int quantity, LocalDate borrowOn, LocalDate dueOn, Instant requestedAt) {
		AssetLoan loan = AssetLoan.request(UUID.randomUUID(), UUID.randomUUID(), "Loa", UUID.randomUUID(), "Lê Hà",
			quantity, "Tập văn nghệ", borrowOn, dueOn, requestedAt);
		ReflectionTestUtils.setField(loan, "id", UUID.randomUUID());
		return loan;
	}

	private static AssetLoan forProgram(AssetLoan loan) {
		return loan.forProgram(LoanProgramType.EVENT, UUID.randomUUID(), "Đêm nhạc");
	}

	private static LocalDate day(int dayOfMonth) {
		return LocalDate.of(2026, 12, dayOfMonth);
	}

}
