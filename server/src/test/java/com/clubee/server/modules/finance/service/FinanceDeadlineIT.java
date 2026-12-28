package com.clubee.server.modules.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.finance.dto.UpdateDuesCampaignRequest;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceClosureKind;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import({TestcontainersConfig.class, TestClubs.class})
class FinanceDeadlineIT {

	private static final LocalTime MORNING = LocalTime.of(8, 0);

	private static final LocalTime LATE_EVENING = LocalTime.of(23, 30);

	private static final LocalTime AFTER_MIDNIGHT = LocalTime.of(0, 30);

	@Autowired
	private TestClubs clubs;

	@Autowired
	private AdvanceRepository advanceRepository;

	@Autowired
	private DuesCampaignRepository campaignRepository;

	@Autowired
	private DuesItemRepository itemRepository;

	@Autowired
	private FinanceTransactionRepository transactionRepository;

	@Autowired
	private GeneralFunds generalFunds;

	@Autowired
	private DuesCommands duesCommands;

	@Autowired
	private ReminderAudience audience;

	@Autowired
	private FinanceNotices notices;

	@Autowired
	private Notifier notifier;

	@Autowired
	private ClubAccess clubAccess;

	@Autowired
	private FinanceViews views;

	@Autowired
	private FundEvents fundEvents;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private JdbcTemplate jdbc;

	private LocalDate today;

	private UUID presidentId;

	private UUID clubId;

	private UUID treasurerId;

	private UUID memberId;

	private Fund fund;

	@BeforeEach
	void setUp() {
		today = clubs.today();
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
		treasurerId = clubs.member(clubId, "Trần Thủ Quỹ");
		clubs.holdsClubPosition(clubId, treasurerId, PositionRole.TREASURER);
		memberId = clubs.member(clubId, "Nguyễn An");
		fund = generalFunds.ensure(clubId);
	}

	@Test
	void advanceIsRemindedWithinTwoDaysAndReportedOnceAfterTheDeadline() {
		Advance later = held(memberId, today.plusDays(3), "Còn ba ngày");
		Advance twoDays = held(memberId, today.plusDays(2), "Còn hai ngày");
		Advance dueToday = held(memberId, today, "Hạn hôm nay");
		Advance late = held(memberId, today.minusDays(1), "Hạn hôm qua");
		long version = versionOf("advance", late.getId());

		sweepAdvances(MORNING);
		sweepAdvances(LATE_EVENING);

		assertThat(titlesOf(memberId)).containsExactlyInAnyOrder("Tạm ứng sắp tới hạn quyết toán: Còn hai ngày",
			"Tạm ứng sắp tới hạn quyết toán: Hạn hôm nay", "Tạm ứng quá hạn quyết toán: Hạn hôm qua");
		assertThat(titlesOf(treasurerId)).containsExactly("Tạm ứng quá hạn quyết toán: Hạn hôm qua");
		assertThat(titlesOf(presidentId)).isEmpty();
		assertThat(bodyOf(memberId, "Tạm ứng sắp tới hạn quyết toán: Còn hai ngày"))
			.isEqualTo("200.000 đ, hạn " + DateText.date(today.plusDays(2)) + ".");
		assertThat(bodyOf(treasurerId, "Tạm ứng quá hạn quyết toán: Hạn hôm qua"))
			.isEqualTo("Nguyễn An, 200.000 đ, hạn " + DateText.date(today.minusDays(1)) + ".");
		assertThat(versionOf("advance", late.getId())).isEqualTo(version);
		assertThat(List.of(markOf("advance", "reminded_at", twoDays.getId()),
			markOf("advance", "reminded_at", dueToday.getId()),
			markOf("advance", "overdue_notified_at", late.getId()))).containsOnly(true);
		assertThat(List.of(markOf("advance", "reminded_at", later.getId()),
			markOf("advance", "overdue_notified_at", dueToday.getId()),
			markOf("advance", "reminded_at", late.getId()))).containsOnly(false);
	}

	@Test
	void theDayTurnsAtMidnightInVietnam() {
		held(memberId, today, "Qua nửa đêm");
		DuesCampaign campaign = campaign("Kỳ qua đêm", today);
		item(campaign, memberId, "Nguyễn An");

		sweepAdvances(today, LATE_EVENING);
		sweepDues(today, LATE_EVENING);
		assertThat(titlesOf(memberId)).containsExactlyInAnyOrder("Tạm ứng sắp tới hạn quyết toán: Qua nửa đêm",
			"Sắp tới hạn đóng quỹ: Kỳ qua đêm");

		sweepAdvances(today.plusDays(1), AFTER_MIDNIGHT);
		sweepDues(today.plusDays(1), AFTER_MIDNIGHT);
		assertThat(titlesOf(memberId)).containsExactlyInAnyOrder("Tạm ứng sắp tới hạn quyết toán: Qua nửa đêm",
			"Sắp tới hạn đóng quỹ: Kỳ qua đêm", "Tạm ứng quá hạn quyết toán: Qua nửa đêm",
			"Quá hạn đóng quỹ: Kỳ qua đêm");
	}

	@Test
	void onlyMoneyStillHeldByTheRequesterCounts() {
		Advance proposed = Advance.propose(fund, memberId, 200_000, "Mới đề xuất", FinanceCategory.EQUIPMENT,
			today.minusDays(1));
		advanceRepository.saveAndFlush(proposed);
		Advance settled = held(memberId, today.minusDays(1), "Đã quyết toán");
		settled.close(AdvanceClosureKind.EXACT, 0, null, treasurerId, Instant.now());
		advanceRepository.saveAndFlush(settled);
		Advance partly = held(memberId, today.minusDays(1), "Quyết toán một phần");
		partly.lineSubmitted();
		partly.lineConfirmed(50_000);
		advanceRepository.saveAndFlush(partly);

		sweepAdvances(MORNING);

		assertThat(titlesOf(memberId)).containsExactly("Tạm ứng quá hạn quyết toán: Quyết toán một phần");
	}

	@Test
	void writingTheAdvanceKeepsTheMark() {
		Advance advance = held(memberId, today.minusDays(1), "Còn giữ dấu");
		Advance staleCopy = advanceRepository.findByIdAndClubId(advance.getId(), clubId).orElseThrow();
		sweepAdvances(MORNING);
		staleCopy.lineSubmitted();
		advanceRepository.saveAndFlush(staleCopy);

		sweepAdvances(MORNING);

		assertThat(titlesOf(memberId)).containsExactly("Tạm ứng quá hạn quyết toán: Còn giữ dấu");
	}

	@Test
	void sweepsRunningTogetherAnnounceOnce() throws Exception {
		held(memberId, today.minusDays(1), "Chạy song song");
		item(campaign("Kỳ song song", today.minusDays(1)), memberId, "Nguyễn An");
		CountDownLatch start = new CountDownLatch(1);
		List<CompletableFuture<Void>> sweeps = IntStream.range(0, 4).mapToObj(index -> CompletableFuture.runAsync(() -> {
			await(start);
			sweepAdvances(MORNING);
			sweepDues(MORNING);
		})).toList();
		start.countDown();
		for (CompletableFuture<Void> sweep : sweeps) {
			sweep.get(30, TimeUnit.SECONDS);
		}

		assertThat(titlesOf(memberId)).containsExactlyInAnyOrder("Tạm ứng quá hạn quyết toán: Chạy song song",
			"Quá hạn đóng quỹ: Kỳ song song");
		assertThat(titlesOf(treasurerId)).containsExactly("Tạm ứng quá hạn quyết toán: Chạy song song");
	}

	@Test
	void aFailedNoticeLeavesNoMarkAndIsSentByTheNextSweep() {
		UUID otherId = clubs.member(clubId, "Lê Bình");
		held(memberId, today.minusDays(2), "Lỗi giữa chừng");
		held(otherId, today.minusDays(1), "Vẫn được báo");
		Notifier failing = mock(Notifier.class, withSettings().defaultAnswer(delegatesTo(notifier)));
		doThrow(new IllegalStateException("down")).when(failing)
			.notify(any(), argThat(notice -> notice != null && notice.title().endsWith("Lỗi giữa chừng")));
		new AdvanceDeadlineScheduler(advanceRepository, audience,
			new FinanceNotices(failing, clubAccess, views, fundEvents), transactionTemplate, clockAt(today, MORNING))
			.sweep();
		assertThat(titlesOf(memberId)).isEmpty();
		assertThat(titlesOf(otherId)).containsExactly("Tạm ứng quá hạn quyết toán: Vẫn được báo");

		sweepAdvances(MORNING);

		assertThat(titlesOf(memberId)).containsExactly("Tạm ứng quá hạn quyết toán: Lỗi giữa chừng");
		assertThat(titlesOf(otherId)).hasSize(1);
	}

	@Test
	void duesAreRemindedWithinThreeDaysAndOnceAfterTheDeadline() {
		item(campaign("Còn bốn ngày", today.plusDays(4)), memberId, "Nguyễn An");
		DuesCampaign soon = campaign("Còn ba ngày", today.plusDays(3));
		DuesItem partial = item(soon, memberId, "Nguyễn An");
		partial.recordPayment(20_000);
		itemRepository.saveAndFlush(partial);
		item(campaign("Hạn hôm nay", today), memberId, "Nguyễn An");
		DuesItem late = item(campaign("Hạn hôm qua", today.minusDays(1)), memberId, "Nguyễn An");
		long version = versionOf("dues_item", late.getId());

		sweepDues(MORNING);
		sweepDues(LATE_EVENING);

		assertThat(titlesOf(memberId)).containsExactlyInAnyOrder("Sắp tới hạn đóng quỹ: Còn ba ngày",
			"Sắp tới hạn đóng quỹ: Hạn hôm nay", "Quá hạn đóng quỹ: Hạn hôm qua");
		assertThat(bodyOf(memberId, "Sắp tới hạn đóng quỹ: Còn ba ngày"))
			.isEqualTo("Bạn còn thiếu 30.000 đ, hạn nộp " + DateText.date(today.plusDays(3)) + ".");
		assertThat(bodyOf(memberId, "Quá hạn đóng quỹ: Hạn hôm qua"))
			.isEqualTo("Bạn còn thiếu 50.000 đ, hạn nộp đã qua ngày " + DateText.date(today.minusDays(1)) + ".");
		assertThat(titlesOf(treasurerId)).isEmpty();
		assertThat(versionOf("dues_item", late.getId())).isEqualTo(version);
	}

	@Test
	void closedCampaignsExemptAndPaidMembersAreLeftAlone() {
		UUID exemptId = clubs.member(clubId, "Lê Bình");
		UUID paidId = clubs.member(clubId, "Phạm Chi");
		DuesCampaign open = campaign("Kỳ đang mở", today.minusDays(1));
		item(open, memberId, "Nguyễn An");
		DuesItem exempt = item(open, exemptId, "Lê Bình");
		exempt.exempt(DuesExemptionKind.EXEMPT, null, 50_000, "Hoàn cảnh khó khăn", treasurerId, Instant.now());
		itemRepository.saveAndFlush(exempt);
		DuesItem paid = item(open, paidId, "Phạm Chi");
		paid.recordPayment(50_000);
		itemRepository.saveAndFlush(paid);
		DuesCampaign closed = campaign("Kỳ đã đóng", today.minusDays(1));
		item(closed, memberId, "Nguyễn An");
		closed.close(treasurerId, Instant.now());
		campaignRepository.saveAndFlush(closed);

		sweepDues(MORNING);

		assertThat(titlesOf(memberId)).containsExactly("Quá hạn đóng quỹ: Kỳ đang mở");
		assertThat(titlesOf(exemptId)).isEmpty();
		assertThat(titlesOf(paidId)).isEmpty();
	}

	@Test
	void aNewDueDateStartsTheRemindersAgain() {
		DuesCampaign campaign = campaign("Dời hạn", today.minusDays(1));
		item(campaign, memberId, "Nguyễn An");
		sweepDues(MORNING);

		duesCommands.update(clubId, campaign.getId(), treasurerId,
			new UpdateDuesCampaignRequest(null, today.plusDays(2).toString(), null, campaign.getVersion()));
		sweepDues(MORNING);
		sweepDues(today.plusDays(3), MORNING);
		sweepDues(today.plusDays(3), LATE_EVENING);

		assertThat(titlesOf(memberId)).containsExactlyInAnyOrder("Quá hạn đóng quỹ: Dời hạn",
			"Sắp tới hạn đóng quỹ: Dời hạn", "Quá hạn đóng quỹ: Dời hạn");
	}

	@Test
	void peopleWhoLeftAndDissolvedClubsHearNothing() {
		Advance advance = held(memberId, today.minusDays(1), "Người đã rời");
		DuesItem item = item(campaign("Kỳ của người rời", today.minusDays(1)), memberId, "Nguyễn An");
		clubs.leave(clubId, memberId);
		sweepAdvances(MORNING);
		sweepDues(MORNING);

		assertThat(titlesOf(memberId)).isEmpty();
		assertThat(titlesOf(treasurerId)).containsExactly("Tạm ứng quá hạn quyết toán: Người đã rời");
		assertThat(markOf("advance", "overdue_notified_at", advance.getId())).isTrue();
		assertThat(markOf("dues_item", "reminded_overdue_at", item.getId())).isTrue();

		UUID stayingId = clubs.member(clubId, "Lê Bình");
		Advance dissolvedAdvance = held(stayingId, today.minusDays(1), "CLB giải thể");
		DuesItem dissolvedItem = item(campaign("Kỳ CLB giải thể", today.minusDays(1)), stayingId, "Lê Bình");
		clubs.dissolve(clubId);
		sweepAdvances(MORNING);
		sweepDues(MORNING);

		assertThat(titlesOf(stayingId)).isEmpty();
		assertThat(titlesOf(treasurerId)).hasSize(1);
		assertThat(markOf("advance", "overdue_notified_at", dissolvedAdvance.getId())).isTrue();
		assertThat(markOf("dues_item", "reminded_overdue_at", dissolvedItem.getId())).isTrue();
	}

	private Advance held(UUID requesterId, LocalDate settleBy, String purpose) {
		FinanceTransaction disbursement = transactionRepository.saveAndFlush(FinanceTransaction.income(fund, 200_000,
			FinanceCategory.SPONSORSHIP, "Tiền thử", today, treasurerId, Instant.now()));
		Advance advance = Advance.propose(fund, requesterId, 200_000, purpose, FinanceCategory.EQUIPMENT, settleBy);
		advance.approve(presidentId, Instant.now());
		advance.disburse(treasurerId, today, disbursement.getId());
		return advanceRepository.saveAndFlush(advance);
	}

	private DuesCampaign campaign(String name, LocalDate dueOn) {
		return campaignRepository.saveAndFlush(
			DuesCampaign.open(clubId, name, 50_000, dueOn, treasurerId, Instant.now()));
	}

	private DuesItem item(DuesCampaign campaign, UUID accountId, String name) {
		return itemRepository.saveAndFlush(
			DuesItem.snapshot(campaign, UUID.randomUUID(), accountId, name, null));
	}

	private void sweepAdvances(LocalTime time) {
		sweepAdvances(today, time);
	}

	private void sweepAdvances(LocalDate day, LocalTime time) {
		new AdvanceDeadlineScheduler(advanceRepository, audience, notices, transactionTemplate, clockAt(day, time))
			.sweep();
	}

	private void sweepDues(LocalTime time) {
		sweepDues(today, time);
	}

	private void sweepDues(LocalDate day, LocalTime time) {
		new DuesReminderScheduler(campaignRepository, itemRepository, audience, notices, transactionTemplate,
			clockAt(day, time)).sweep();
	}

	private static Clock clockAt(LocalDate day, LocalTime time) {
		return Clock.fixed(day.atTime(time).atZone(ClockConfig.ZONE).toInstant(), ClockConfig.ZONE);
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await();
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	private List<String> titlesOf(UUID accountId) {
		return jdbc.queryForList("""
			SELECT n.title FROM notification n JOIN notification_recipient r ON r.notification_id = n.id
			WHERE r.account_id = ? AND n.category = 'FINANCE' ORDER BY n.created_at
			""", String.class, accountId);
	}

	private String bodyOf(UUID accountId, String title) {
		return jdbc.queryForObject("""
			SELECT n.body FROM notification n JOIN notification_recipient r ON r.notification_id = n.id
			WHERE r.account_id = ? AND n.title = ?
			""", String.class, accountId, title);
	}

	private long versionOf(String table, UUID id) {
		return jdbc.queryForObject("SELECT version FROM " + table + " WHERE id = ?", Long.class, id);
	}

	private boolean markOf(String table, String column, UUID id) {
		return jdbc.queryForObject("SELECT " + column + " IS NOT NULL FROM " + table + " WHERE id = ?",
			Boolean.class, id);
	}

}
