package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.finance.dto.CloseDuesCampaignRequest;
import com.clubee.server.modules.finance.dto.OpenDuesRequest;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.RecordDuesPaymentRequest;
import com.clubee.server.modules.finance.dto.SetDuesExemptionRequest;
import com.clubee.server.modules.finance.dto.UpdateDuesCampaignRequest;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.DuesPayment;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.DuesPaymentRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DuesCommandsTest {

	private final UUID treasurerId = UUID.randomUUID();

	private final UUID memberA = UUID.randomUUID();

	private final UUID memberB = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Mock
	private FinanceGate gate;

	@Mock
	private DuesCampaignRepository campaignRepository;

	@Mock
	private DuesItemRepository itemRepository;

	@Mock
	private DuesPaymentRepository paymentRepository;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private GeneralFunds generalFunds;

	@Mock
	private DuesViews duesViews;

	@Mock
	private FinanceViews views;

	@Mock
	private MembershipQuery membershipQuery;

	private DuesCommands commands;

	@Mock
	private MemberDepartments departments;

	@Mock
	private FinanceAudit financeAudit;

	@Mock
	private FinanceNotices notices;

	@BeforeEach
	void setUp() {
		commands = new DuesCommands(gate, campaignRepository, itemRepository, paymentRepository,
			transactionRepository, generalFunds, duesViews, views, membershipQuery, departments, financeAudit,
			notices, Clock.fixed(NOW, ClockConfig.ZONE));
		givenViewer(treasurerId, FinanceFixtures.treasurer());
		when(generalFunds.ensure(CLUB_ID)).thenReturn(fund);
		when(membershipQuery.findByStatuses(CLUB_ID, DuesService.DUES_STATUSES)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, memberA, MemberStatus.ACTIVE, TODAY),
			new MembershipView(UUID.randomUUID(), CLUB_ID, memberB, MemberStatus.PROBATION, TODAY)));
		when(views.people(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return ids.stream().collect(Collectors.toMap(Function.identity(),
				id -> new PersonRefResponse(id, id.equals(memberA) ? "Nguyễn An" : "Lê Bình")));
		});
		when(campaignRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));
		when(itemRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(transactionRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));
	}

	@Test
	void treasurerOpensCampaignFromCurrentDuesMembers() {
		commands.open(CLUB_ID, treasurerId, new OpenDuesRequest(" Học kỳ 1 ", 50_000L, "2026-12-31",
			List.of(new OpenDuesRequest.Exemption(memberB.toString(), "REDUCED", 20_000L, "Hoàn cảnh khó khăn"))));

		ArgumentCaptor<DuesCampaign> campaign = ArgumentCaptor.forClass(DuesCampaign.class);
		verify(campaignRepository).saveAndFlush(campaign.capture());
		assertThat(campaign.getValue().getName()).isEqualTo("Học kỳ 1");
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<DuesItem>> items = ArgumentCaptor.forClass(List.class);
		verify(itemRepository).saveAll(items.capture());
		Map<UUID, DuesItem> byAccount = items.getValue().stream()
			.collect(Collectors.toMap(DuesItem::getAccountId, Function.identity()));
		assertThat(byAccount.get(memberA).getAmountDue()).isEqualTo(50_000);
		assertThat(byAccount.get(memberA).getMemberName()).isEqualTo("Nguyễn An");
		assertThat(byAccount.get(memberB).getAmountDue()).isEqualTo(20_000);
		assertThat(byAccount.get(memberB).getExemptionKind()).isEqualTo(DuesExemptionKind.REDUCED);
		assertThat(byAccount.get(memberB).getExemptionBy()).isEqualTo(treasurerId);
	}

	@Test
	void openValidationReportsEveryBadField() {
		OpenDuesRequest request = new OpenDuesRequest("ab", 0L, "2026-12-17", List.of(
			new OpenDuesRequest.Exemption(UUID.randomUUID().toString(), "HALF", null, "ngắn"),
			new OpenDuesRequest.Exemption(memberA.toString(), "REDUCED", 900L, "Hoàn cảnh khó khăn")));

		assertThatThrownBy(() -> commands.open(CLUB_ID, treasurerId, request))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getFieldErrorKeys()).containsOnlyKeys("name", "amount", "dueOn",
					"exemptions[0].userId", "exemptions[0].kind", "exemptions[0].reason");
			});
		verify(campaignRepository, never()).saveAndFlush(any());
	}

	@Test
	void openNeedsBoardViewThenLedgerPermission() {
		UUID memberId = UUID.randomUUID();
		givenViewer(memberId, Set.of(Permission.FIN_10));
		assertThatThrownBy(() -> commands.open(CLUB_ID, memberId, validOpen()))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.viewDues"));

		UUID presidentId = UUID.randomUUID();
		givenViewer(presidentId, FinanceFixtures.president());
		assertThatThrownBy(() -> commands.open(CLUB_ID, presidentId, validOpen()))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.manageDues"));
	}

	@Test
	void amountCannotChangeOnceSomeonePaid() {
		DuesCampaign campaign = givenCampaign(50_000L);
		DuesItem paid = givenItem(campaign, memberA);
		paid.recordPayment(10_000);
		when(itemRepository.findByCampaignId(campaign.getId())).thenReturn(List.of(paid));

		assertThatThrownBy(() -> commands.update(CLUB_ID, campaign.getId(), treasurerId,
			new UpdateDuesCampaignRequest(null, null, 0L, campaign.getVersion())))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.HAS_PAYMENTS);
	}

	@Test
	void newAmountMustStayAboveReducedLevelsAndFollowsFullPayers() {
		DuesCampaign campaign = givenCampaign(50_000L);
		DuesItem full = givenItem(campaign, memberA);
		DuesItem reduced = givenItem(campaign, memberB);
		reduced.exempt(DuesExemptionKind.REDUCED, 30_000L, 50_000L, "Hoàn cảnh khó khăn", treasurerId, NOW);
		when(itemRepository.findByCampaignId(campaign.getId())).thenReturn(List.of(full, reduced));

		assertThatThrownBy(() -> commands.update(CLUB_ID, campaign.getId(), treasurerId,
			new UpdateDuesCampaignRequest(null, null, 30_000L, campaign.getVersion())))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsEntry("amount", "validation.finance.dues.amount.belowReduced"));

		commands.update(CLUB_ID, campaign.getId(), treasurerId,
			new UpdateDuesCampaignRequest("Học kỳ 2", "2026-12-25", 60_000L, campaign.getVersion()));
		assertThat(campaign.getAmount()).isEqualTo(60_000);
		assertThat(campaign.getName()).isEqualTo("Học kỳ 2");
		assertThat(full.getAmountDue()).isEqualTo(60_000);
		assertThat(reduced.getAmountDue()).isEqualTo(30_000);
	}

	@Test
	void onlyANewDueDateForgetsEarlierReminders() {
		DuesCampaign campaign = givenCampaign(50_000L);
		when(itemRepository.findByCampaignId(campaign.getId())).thenReturn(List.of());

		commands.update(CLUB_ID, campaign.getId(), treasurerId,
			new UpdateDuesCampaignRequest("Học kỳ 2", campaign.getDueOn().toString(), null, campaign.getVersion()));
		verify(itemRepository, never()).clearReminders(any());

		commands.update(CLUB_ID, campaign.getId(), treasurerId, new UpdateDuesCampaignRequest(null,
			campaign.getDueOn().plusDays(5).toString(), null, campaign.getVersion()));
		verify(itemRepository).clearReminders(campaign.getId());
	}

	@Test
	void versionIsCheckedBeforeClosedState() {
		DuesCampaign campaign = givenCampaign(50_000L);
		campaign.close(treasurerId, NOW);

		assertThatThrownBy(() -> commands.close(CLUB_ID, campaign.getId(), treasurerId,
			new CloseDuesCampaignRequest(campaign.getVersion() + 1)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);
		assertThatThrownBy(() -> commands.close(CLUB_ID, campaign.getId(), treasurerId,
			new CloseDuesCampaignRequest(campaign.getVersion())))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.CAMPAIGN_CLOSED);
	}

	@Test
	void exemptionIsValidatedBeforeComparingWithPaidAmount() {
		DuesCampaign campaign = givenCampaign(50_000L);
		DuesItem item = givenItem(campaign, memberA);
		item.recordPayment(30_000);

		assertThatThrownBy(() -> commands.setExemption(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new SetDuesExemptionRequest("EXEMPT", null, "ngắn", item.getVersion())))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);
		assertThatThrownBy(() -> commands.setExemption(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new SetDuesExemptionRequest("EXEMPT", null, "Hoàn cảnh khó khăn", item.getVersion())))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.BELOW_PAID);
				assertThat(error.getArgs()).containsExactly("Nguyễn An", "30.000 ₫");
			});

		commands.setExemption(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new SetDuesExemptionRequest("REDUCED", 30_000L, "Hoàn cảnh khó khăn", item.getVersion()));
		assertThat(item.getAmountDue()).isEqualTo(30_000);
		assertThat(item.status().name()).isEqualTo("PAID");

		commands.setExemption(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new SetDuesExemptionRequest("NONE", null, null, item.getVersion()));
		assertThat(item.getAmountDue()).isEqualTo(50_000);
		assertThat(item.getExemptionKind()).isNull();
	}

	@Test
	void paymentPostsDuesIncomeIntoGeneralFund() {
		DuesCampaign campaign = givenCampaign(50_000L);
		DuesItem item = givenItem(campaign, memberA);

		commands.recordPayment(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new RecordDuesPaymentRequest(20_000L, "2026-12-17", item.getVersion()));

		ArgumentCaptor<FinanceTransaction> income = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(income.capture());
		assertThat(income.getValue().getType()).isEqualTo(TransactionType.INCOME);
		assertThat(income.getValue().getStatus()).isEqualTo(TransactionStatus.POSTED);
		assertThat(income.getValue().getCategory()).isEqualTo(FinanceCategory.MEMBER_DUES);
		assertThat(income.getValue().getFundId()).isEqualTo(fund.getId());
		assertThat(income.getValue().getAmount()).isEqualTo(20_000);
		assertThat(income.getValue().getDescription()).isEqualTo("Đóng quỹ Học kỳ 1: Nguyễn An");
		assertThat(income.getValue().getOccurredOn()).isEqualTo(TODAY.minusDays(1));
		ArgumentCaptor<DuesPayment> payment = ArgumentCaptor.forClass(DuesPayment.class);
		verify(paymentRepository).saveAndFlush(payment.capture());
		assertThat(payment.getValue().getTransactionId()).isEqualTo(income.getValue().getId());
		assertThat(item.getPaidAmount()).isEqualTo(20_000);
		assertThat(item.owed()).isEqualTo(30_000);
		verify(notices).duesPaid(campaign, item, 20_000L, treasurerId);
	}

	@Test
	void paymentRefusesSettledItemsAndAmountsAboveOwed() {
		DuesCampaign campaign = givenCampaign(50_000L);
		DuesItem item = givenItem(campaign, memberA);
		item.recordPayment(40_000);

		assertThatThrownBy(() -> commands.recordPayment(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new RecordDuesPaymentRequest(20_000L, "2026-12-19", item.getVersion())))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsOnlyKeys("amount", "paidOn"));

		item.recordPayment(10_000);
		assertThatThrownBy(() -> commands.recordPayment(CLUB_ID, campaign.getId(), item.getId(), treasurerId,
			new RecordDuesPaymentRequest(1_000L, "2026-12-18", item.getVersion())))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.ALREADY_PAID);
		verify(transactionRepository, never()).saveAndFlush(any());
	}

	@Test
	void unknownItemIsNotFoundBeforePermission() {
		DuesCampaign campaign = givenCampaign(50_000L);
		UUID presidentId = UUID.randomUUID();
		givenViewer(presidentId, FinanceFixtures.president());

		assertThatThrownBy(() -> commands.recordPayment(CLUB_ID, campaign.getId(), UUID.randomUUID(), presidentId,
			new RecordDuesPaymentRequest(1_000L, "2026-12-18", 0L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.ITEM_NOT_FOUND);
	}

	@Test
	void campaignOfAnotherClubIsNotFound() {
		UUID foreignCampaign = UUID.randomUUID();
		when(campaignRepository.lockByIdAndClubId(foreignCampaign, CLUB_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> commands.close(CLUB_ID, foreignCampaign, treasurerId, new CloseDuesCampaignRequest(0L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.CAMPAIGN_NOT_FOUND);
		assertThatThrownBy(() -> commands.setExemption(CLUB_ID, foreignCampaign, UUID.randomUUID(), treasurerId,
			new SetDuesExemptionRequest("NONE", null, null, 0L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.ITEM_NOT_FOUND);
	}

	private OpenDuesRequest validOpen() {
		return new OpenDuesRequest("Học kỳ 1", 50_000L, "2026-12-31", List.of());
	}

	private DuesCampaign givenCampaign(long amount) {
		DuesCampaign campaign = withId(DuesCampaign.open(CLUB_ID, "Học kỳ 1", amount, TODAY.plusDays(10),
			treasurerId, NOW));
		ReflectionTestUtils.setField(campaign, "version", 2L);
		when(campaignRepository.lockByIdAndClubId(campaign.getId(), CLUB_ID)).thenReturn(Optional.of(campaign));
		return campaign;
	}

	private DuesItem givenItem(DuesCampaign campaign, UUID accountId) {
		DuesItem item = withId(DuesItem.snapshot(campaign, UUID.randomUUID(), accountId,
			accountId.equals(memberA) ? "Nguyễn An" : "Lê Bình", null));
		ReflectionTestUtils.setField(item, "version", 1L);
		when(itemRepository.findByIdAndCampaignId(item.getId(), campaign.getId())).thenReturn(Optional.of(item));
		return item;
	}

	private void givenViewer(UUID accountId, Set<Permission> permissions) {
		FinanceViewer viewer = FinanceFixtures.viewer(accountId, permissions);
		when(gate.enter(eq(CLUB_ID), eq(accountId))).thenReturn(viewer);
		when(gate.enterForWrite(eq(CLUB_ID), eq(accountId))).thenReturn(viewer);
	}

	private static <T> T withId(T entity) {
		if (ReflectionTestUtils.getField(entity, "id") == null) {
			ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
			ReflectionTestUtils.setField(entity, "createdAt", NOW);
		}
		return entity;
	}

}
