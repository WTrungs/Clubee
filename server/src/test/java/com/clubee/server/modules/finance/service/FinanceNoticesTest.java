package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceLine;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FinanceNoticesTest {

	private final UUID proposerId = UUID.randomUUID();

	private final UUID presidentId = UUID.randomUUID();

	private final UUID treasurerId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Mock
	private Notifier notifier;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private FinanceViews views;

	private FinanceNotices notices;

	@BeforeEach
	void setUp() {
		notices = new FinanceNotices(notifier, clubAccess, views, FinanceFixtures.fundEvents());
		lenient().when(views.person(proposerId)).thenReturn(new PersonRefResponse(proposerId, "Nguyễn An"));
		lenient().when(views.person(presidentId)).thenReturn(new PersonRefResponse(presidentId, "Lê Chủ Nhiệm"));
		lenient().when(views.person(treasurerId)).thenReturn(new PersonRefResponse(treasurerId, "Trần Thủ Quỹ"));
	}

	@Test
	void sharedMoneyIsAnnouncedToTheBoardOfTheReceivingClub() {
		UUID partnerClubId = UUID.randomUUID();
		UUID partnerPresidentId = UUID.randomUUID();
		when(clubAccess.holdersOf(partnerClubId, Permission.EVT_13, AccessScope.club()))
			.thenReturn(Set.of(partnerPresidentId));

		notices.shareReceived(partnerClubId, "CLB Guitar chia 300.000 đ cho CLB bạn", "Công hậu cần", treasurerId);
		notices.shareReceived(partnerClubId, "CLB Guitar chia 300.000 đ cho CLB bạn", "", treasurerId);

		List<Sent> sent = sent(2);
		assertThat(sent.getFirst().recipients()).containsExactly(partnerPresidentId);
		Notice notice = sent.getFirst().notice();
		assertThat(notice.clubId()).isEqualTo(partnerClubId);
		assertThat(notice.category()).isEqualTo(NotificationCategory.FINANCE);
		assertThat(notice.body()).isEqualTo("Công hậu cần");
		assertThat(notice.target()).isEqualTo(NotificationTarget.eventShared(partnerClubId));
		assertThat(notice.actorId()).isEqualTo(treasurerId);
		assertThat(sent.getLast().notice().body()).isEmpty();
	}

	@Test
	void expenseProposalGoesToApproversWithAmountFundAndProposer() {
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 1_500_000);
		givenHolders(Permission.FIN_04, presidentId);

		notices.expenseProposed(proposal, fund, proposerId);

		List<Sent> sent = sent(1);
		assertThat(sent.getFirst().recipients()).containsExactly(presidentId);
		Notice notice = sent.getFirst().notice();
		assertThat(notice.category()).isEqualTo(NotificationCategory.FINANCE);
		assertThat(notice.title()).isEqualTo("Khoản chi cần duyệt: Mua dây đàn");
		assertThat(notice.body()).isEqualTo("1.500.000 đ từ Quỹ chung, đề xuất bởi Nguyễn An.");
		assertThat(notice.target()).isEqualTo(NotificationTarget.finance(CLUB_ID, proposal.getId()));
		assertThat(notice.actorId()).isEqualTo(proposerId);
	}

	@Test
	void approvalTellsProposerAndLedgerKeepersExceptProposer() {
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 400_000);
		givenHolders(Permission.FIN_03, treasurerId, proposerId);

		notices.expenseApproved(proposal, presidentId);

		List<Sent> sent = sent(2);
		assertThat(sent.get(0).recipients()).containsExactly(proposerId);
		assertThat(sent.get(0).notice().title()).isEqualTo("Khoản chi đã được duyệt: Mua dây đàn");
		assertThat(sent.get(0).notice().body()).isEmpty();
		assertThat(sent.get(1).recipients()).containsExactly(treasurerId);
		assertThat(sent.get(1).notice().title()).isEqualTo("Khoản chi chờ ghi sổ: Mua dây đàn");
		assertThat(sent.get(1).notice().body()).isEqualTo("400.000 đ, duyệt bởi Lê Chủ Nhiệm.");
	}

	@Test
	void rejectionNamesTheKindOfRequest() {
		FinanceTransaction income = FinanceFixtures.income(fund, treasurerId, 300_000);
		FinanceTransaction decrease = FinanceFixtures.decrease(fund, income, treasurerId, 20_000);

		notices.rejected(decrease, presidentId, "Không đúng số");
		notices.rejected(FinanceFixtures.proposal(fund, proposerId, 1_000), presidentId, "Thiếu báo giá");

		List<Sent> sent = sent(2);
		assertThat(sent.get(0).recipients()).containsExactly(treasurerId);
		assertThat(sent.get(0).notice().title()).isEqualTo("Điều chỉnh giảm quỹ bị từ chối: Ghi nhầm số");
		assertThat(sent.get(0).notice().body()).isEqualTo("Lý do: Không đúng số");
		assertThat(sent.get(1).notice().title()).isEqualTo("Khoản chi bị từ chối: Mua dây đàn");
	}

	@Test
	void decreaseProposalQuotesOriginalAndReason() {
		FinanceTransaction income = FinanceFixtures.income(fund, treasurerId, 300_000);
		FinanceTransaction decrease = FinanceFixtures.decrease(fund, income, treasurerId, 20_000);
		givenHolders(Permission.FIN_06, presidentId);

		notices.decreaseProposed(decrease, income, fund, treasurerId);

		Notice notice = sent(1).getFirst().notice();
		assertThat(notice.title()).isEqualTo("Điều chỉnh giảm quỹ cần duyệt: Tài trợ");
		assertThat(notice.body()).isEqualTo("Giảm 20.000 đ ở Quỹ chung. Lý do: Ghi nhầm số");
	}

	@Test
	void supplementGoesToApproversExceptProposerAndWarnsProposer() {
		FinanceTransaction original = FinanceFixtures.proposal(fund, proposerId, 100_000);
		FinanceTransaction supplement = FinanceFixtures.proposal(fund, proposerId, 30_000);
		givenHolders(Permission.FIN_04, presidentId, proposerId);

		notices.supplementProposed(original, supplement, 30_000, treasurerId);

		List<Sent> sent = sent(2);
		String body = "Chi thực tế vượt 30.000 đ so với số đã duyệt của \"Mua dây đàn\".";
		assertThat(sent.get(0).recipients()).containsExactly(presidentId);
		assertThat(sent.get(0).notice().title()).isEqualTo("Khoản chi bổ sung cần duyệt: Mua dây đàn");
		assertThat(sent.get(0).notice().body()).isEqualTo(body);
		assertThat(sent.get(0).notice().target().id()).isEqualTo(supplement.getId().toString());
		assertThat(sent.get(1).recipients()).containsExactly(proposerId);
		assertThat(sent.get(1).notice().title()).isEqualTo("Khoản chi của bạn vượt số đã duyệt: Mua dây đàn");
		assertThat(sent.get(1).notice().body()).isEqualTo(body + " Phần vượt chờ duyệt bổ sung.");
	}

	@Test
	void cancellationReachesProposerApproverAndLedgerKeepersOnce() {
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 50_000);
		ReflectionTestUtils.setField(proposal, "approverId", presidentId);
		givenHolders(Permission.FIN_03, treasurerId, presidentId);

		notices.cancelled(proposal, proposerId, "Không mua nữa");

		Sent sent = sent(1).getFirst();
		assertThat(sent.recipients()).containsExactly(proposerId, presidentId, treasurerId);
		assertThat(sent.notice().title()).isEqualTo("Khoản chi đã bị hủy: Mua dây đàn");
		assertThat(sent.notice().body()).isEqualTo("Lý do: Không mua nữa");
	}

	@Test
	void advanceNoticesPointAtTheAdvance() {
		Advance advance = FinanceFixtures.advance(fund, proposerId, 200_000);
		givenHolders(Permission.FIN_08, presidentId);
		givenHolders(Permission.FIN_09, treasurerId);

		notices.advanceProposed(advance, fund, proposerId);
		notices.advanceApproved(advance, fund, presidentId);
		notices.advanceDisbursed(advance, treasurerId);

		List<Sent> sent = sent(4);
		assertThat(sent.get(0).recipients()).containsExactly(presidentId);
		assertThat(sent.get(0).notice().title()).isEqualTo("Tạm ứng chờ duyệt: Mua dây đàn cho buổi tập");
		assertThat(sent.get(0).notice().body()).isEqualTo("Nguyễn An đề xuất 200.000 đ từ Quỹ chung.");
		assertThat(sent.get(0).notice().target()).isEqualTo(NotificationTarget.advance(CLUB_ID, advance.getId()));
		assertThat(sent.get(1).notice().body()).isEqualTo("Chờ Thủ quỹ ghi đã ứng.");
		assertThat(sent.get(2).recipients()).containsExactly(treasurerId);
		assertThat(sent.get(2).notice().body()).isEqualTo("200.000 đ từ Quỹ chung.");
		assertThat(sent.get(3).notice().title()).isEqualTo("Đã nhận tạm ứng: Mua dây đàn cho buổi tập");
		assertThat(sent.get(3).notice().body()).isEqualTo("200.000 đ. Quyết toán trước 01/01/2027.");
	}

	@Test
	void settlementLinesAndClosingDescribeTheOutcome() {
		Advance advance = FinanceFixtures.advance(fund, proposerId, 200_000);
		AdvanceLine line = AdvanceLine.submit(advance, 50_000, "Dây đàn", TODAY, NOW);

		notices.lineDecided(advance, line, true, null, treasurerId);
		notices.lineDecided(advance, line, false, "Mờ hóa đơn", treasurerId);
		notices.advanceSettled(advance, 20_000, treasurerId);
		notices.advanceSettled(advance, -15_000, treasurerId);
		notices.advanceSettled(advance, 0, treasurerId);

		List<Sent> sent = sent(5);
		assertThat(sent.get(0).notice().title())
			.isEqualTo("Chứng từ quyết toán đã được xác nhận: Mua dây đàn cho buổi tập");
		assertThat(sent.get(0).notice().body()).isEqualTo("50.000 đ (Dây đàn).");
		assertThat(sent.get(1).notice().title()).isEqualTo("Chứng từ quyết toán bị trả lại: Mua dây đàn cho buổi tập");
		assertThat(sent.get(1).notice().body())
			.isEqualTo("50.000 đ (Dây đàn). Lý do: Mờ hóa đơn. Nộp lại bằng lần nộp mới.");
		assertThat(sent.get(2).notice().body()).isEqualTo("Đã nhận lại 20.000 đ tiền thừa.");
		assertThat(sent.get(3).notice().body()).isEqualTo("Phần chi vượt 15.000 đ chờ ban chủ nhiệm duyệt.");
		assertThat(sent.get(4).notice().body()).isEqualTo("Số chi khớp số đã ứng.");
	}

	@Test
	void topUpGoesToApproversExceptRequester() {
		Advance advance = FinanceFixtures.advance(fund, proposerId, 200_000);
		FinanceTransaction topUp = FinanceFixtures.proposal(fund, proposerId, 15_000);
		givenHolders(Permission.FIN_08, presidentId, proposerId);

		notices.topUpProposed(advance, topUp, fund, treasurerId);

		Sent sent = sent(1).getFirst();
		assertThat(sent.recipients()).containsExactly(presidentId);
		assertThat(sent.notice().title()).isEqualTo("Khoản chi cần duyệt: Mua dây đàn");
		assertThat(sent.notice().body()).isEqualTo("15.000 đ từ Quỹ chung, phần chi vượt tạm ứng.");
		assertThat(sent.notice().target()).isEqualTo(NotificationTarget.finance(CLUB_ID, topUp.getId()));
	}

	@Test
	void duesSkipFullyExemptMembersAndReportWhatIsLeft() {
		DuesCampaign campaign = DuesCampaign.open(CLUB_ID, "Học kỳ 1", 50_000, TODAY.plusDays(10), treasurerId, NOW);
		ReflectionTestUtils.setField(campaign, "id", UUID.randomUUID());
		UUID exemptId = UUID.randomUUID();
		DuesItem paying = DuesItem.snapshot(campaign, UUID.randomUUID(), proposerId, "Nguyễn An", null);
		DuesItem exempt = DuesItem.snapshot(campaign, UUID.randomUUID(), exemptId, "Lê Bình", null);
		exempt.exempt(DuesExemptionKind.EXEMPT, null, 50_000, "Hoàn cảnh khó khăn", treasurerId, Instant.now());

		notices.duesOpened(campaign, List.of(paying, exempt), treasurerId);
		paying.recordPayment(20_000);
		notices.duesPaid(campaign, paying, 20_000, treasurerId);
		paying.recordPayment(30_000);
		notices.duesPaid(campaign, paying, 30_000, treasurerId);

		List<Sent> sent = sent(3);
		assertThat(sent.get(0).recipients()).containsExactly(proposerId);
		assertThat(sent.get(0).notice().title()).isEqualTo("Đóng quỹ: Học kỳ 1");
		assertThat(sent.get(0).notice().body()).isEqualTo("Mức của bạn 50.000 đ, hạn nộp 28/12/2026.");
		assertThat(sent.get(0).notice().target()).isEqualTo(NotificationTarget.dues(CLUB_ID, campaign.getId()));
		assertThat(sent.get(1).notice().body()).isEqualTo("Đã nhận 20.000 đ, còn thiếu 30.000 đ.");
		assertThat(sent.get(2).notice().body()).isEqualTo("Đã nhận 30.000 đ. Bạn đã nộp đủ.");
	}

	@Test
	void advanceDeadlineNoticesComeFromTheSystem() {
		Advance advance = FinanceFixtures.advance(fund, proposerId, 200_000);
		givenHolders(Permission.FIN_09, treasurerId, proposerId);

		notices.advanceDueSoon(advance);
		notices.advanceOverdue(advance, true);

		List<Sent> sent = sent(2);
		assertThat(sent.get(0).recipients()).containsExactly(proposerId);
		assertThat(sent.get(0).notice().title())
			.isEqualTo("Tạm ứng sắp tới hạn quyết toán: Mua dây đàn cho buổi tập");
		assertThat(sent.get(0).notice().body()).isEqualTo("200.000 đ, hạn 01/01/2027.");
		assertThat(sent.get(1).recipients()).containsExactlyInAnyOrder(proposerId, treasurerId);
		assertThat(sent.get(1).notice().title())
			.isEqualTo("Tạm ứng quá hạn quyết toán: Mua dây đàn cho buổi tập");
		assertThat(sent.get(1).notice().body()).isEqualTo("Nguyễn An, 200.000 đ, hạn 01/01/2027.");
		assertThat(sent).allSatisfy(item -> {
			assertThat(item.notice().actorId()).isNull();
			assertThat(item.notice().category()).isEqualTo(NotificationCategory.FINANCE);
			assertThat(item.notice().target()).isEqualTo(NotificationTarget.advance(CLUB_ID, advance.getId()));
		});
	}

	@Test
	void overdueAdvanceOfSomeoneWhoLeftOnlyReachesLedgerKeepers() {
		Advance advance = FinanceFixtures.advance(fund, proposerId, 200_000);
		givenHolders(Permission.FIN_09, treasurerId);

		notices.advanceOverdue(advance, false);

		assertThat(sent(1).getFirst().recipients()).containsExactly(treasurerId);
	}

	@Test
	void duesRemindersTellHowMuchIsStillOwed() {
		DuesCampaign campaign = DuesCampaign.open(CLUB_ID, "Học kỳ 1", 50_000, TODAY.plusDays(3), treasurerId, NOW);
		ReflectionTestUtils.setField(campaign, "id", UUID.randomUUID());
		DuesItem item = DuesItem.snapshot(campaign, UUID.randomUUID(), proposerId, "Nguyễn An", null);
		item.recordPayment(20_000);

		notices.duesDueSoon(campaign, item);
		notices.duesOverdue(campaign, item);

		List<Sent> sent = sent(2);
		assertThat(sent.get(0).recipients()).containsExactly(proposerId);
		assertThat(sent.get(0).notice().title()).isEqualTo("Sắp tới hạn đóng quỹ: Học kỳ 1");
		assertThat(sent.get(0).notice().body()).isEqualTo("Bạn còn thiếu 30.000 đ, hạn nộp 21/12/2026.");
		assertThat(sent.get(1).notice().title()).isEqualTo("Quá hạn đóng quỹ: Học kỳ 1");
		assertThat(sent.get(1).notice().body())
			.isEqualTo("Bạn còn thiếu 30.000 đ, hạn nộp đã qua ngày 21/12/2026.");
		assertThat(sent.get(1).notice().target()).isEqualTo(NotificationTarget.dues(CLUB_ID, campaign.getId()));
	}

	private void givenHolders(Permission permission, UUID... holders) {
		when(clubAccess.holdersOf(CLUB_ID, permission, AccessScope.club())).thenReturn(Set.of(holders));
	}

	@SuppressWarnings("unchecked")
	private List<Sent> sent(int count) {
		ArgumentCaptor<Collection<UUID>> recipients = ArgumentCaptor.forClass(Collection.class);
		ArgumentCaptor<Notice> notice = ArgumentCaptor.forClass(Notice.class);
		verify(notifier, times(count)).notify(recipients.capture(), notice.capture());
		List<Sent> sent = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			sent.add(new Sent(List.copyOf(recipients.getAllValues().get(i)), notice.getAllValues().get(i)));
		}
		return sent;
	}

	private record Sent(List<UUID> recipients, Notice notice) {
	}

}
