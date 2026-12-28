package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DuesReminderSchedulerTest {

	@Mock
	private DuesCampaignRepository campaignRepository;

	@Mock
	private DuesItemRepository itemRepository;

	@Mock
	private ReminderAudience audience;

	@Mock
	private FinanceNotices notices;

	@Mock
	private TransactionTemplate transactionTemplate;

	private DuesReminderScheduler scheduler;

	@BeforeEach
	void setUp() {
		scheduler = new DuesReminderScheduler(campaignRepository, itemRepository, audience, notices,
			transactionTemplate, Clock.fixed(NOW, ClockConfig.ZONE));
		doAnswer(call -> {
			call.<Consumer<TransactionStatus>>getArgument(0).accept(null);
			return null;
		}).when(transactionTemplate).executeWithoutResult(any());
		when(audience.clubIsRunning(CLUB_ID)).thenReturn(true);
		when(audience.stillInClub(any(), any())).thenReturn(true);
		when(itemRepository.markRemindedSoon(any(), any())).thenReturn(1);
		when(itemRepository.markRemindedOverdue(any(), any())).thenReturn(1);
	}

	@Test
	void remindsOnlyItemsItManagedToMark() {
		DuesCampaign soon = campaign(TODAY.plusDays(3));
		DuesCampaign late = campaign(TODAY.minusDays(1));
		DuesItem soonItem = item(soon);
		DuesItem soonMarkedElsewhere = item(soon);
		DuesItem lateItem = item(late);
		DuesItem lateMarkedElsewhere = item(late);
		givenSoon(soonItem, soonMarkedElsewhere);
		givenOverdue(lateItem, lateMarkedElsewhere);
		when(itemRepository.markRemindedSoon(soonMarkedElsewhere.getId(), NOW)).thenReturn(0);
		when(itemRepository.markRemindedOverdue(lateMarkedElsewhere.getId(), NOW)).thenReturn(0);

		scheduler.sweep();

		verify(notices).duesDueSoon(soon, soonItem);
		verify(notices).duesOverdue(late, lateItem);
		verifyNoMoreInteractions(notices);
	}

	@Test
	void oneFailingItemDoesNotStopTheOthers() {
		DuesCampaign soon = campaign(TODAY);
		DuesItem broken = item(soon);
		DuesItem next = item(soon);
		givenSoon(broken, next);
		doThrow(new IllegalStateException("down")).when(notices).duesDueSoon(soon, broken);

		scheduler.sweep();

		verify(notices).duesDueSoon(soon, next);
	}

	@Test
	void whatChangedSinceTheScanIsCheckedAgainUnderTheCampaignLock() {
		DuesCampaign closed = campaign(TODAY.plusDays(1));
		DuesCampaign postponed = campaign(TODAY.plusDays(1));
		DuesCampaign open = campaign(TODAY.plusDays(1));
		DuesCampaign extended = campaign(TODAY.minusDays(1));
		DuesItem inClosed = item(closed);
		DuesItem inPostponed = item(postponed);
		DuesItem justPaid = item(open);
		DuesItem inExtended = item(extended);
		givenSoon(inClosed, inPostponed, justPaid);
		givenOverdue(inExtended);
		closed.close(UUID.randomUUID(), NOW);
		postponed.reschedule(TODAY.plusDays(4));
		justPaid.recordPayment(50_000);
		extended.reschedule(TODAY);

		scheduler.sweep();

		verify(itemRepository, never()).markRemindedSoon(any(), any());
		verify(itemRepository, never()).markRemindedOverdue(any(), any());
		verifyNoInteractions(notices);
	}

	@Test
	void dissolvedClubAndPeopleWhoLeftAreMarkedInSilence() {
		DuesCampaign late = campaign(TODAY.minusDays(1));
		DuesItem left = item(late);
		givenOverdue(left);
		when(audience.stillInClub(CLUB_ID, left.getAccountId())).thenReturn(false);
		scheduler.sweep();

		when(audience.stillInClub(CLUB_ID, left.getAccountId())).thenReturn(true);
		when(audience.clubIsRunning(CLUB_ID)).thenReturn(false);
		DuesItem dissolved = item(late);
		givenOverdue(dissolved);
		scheduler.sweep();

		verify(itemRepository).markRemindedOverdue(left.getId(), NOW);
		verify(itemRepository).markRemindedOverdue(dissolved.getId(), NOW);
		verifyNoInteractions(notices);
	}

	private void givenSoon(DuesItem... items) {
		when(itemRepository.findNotRemindedSoon(TODAY, TODAY.plusDays(3))).thenReturn(List.of(items));
	}

	private void givenOverdue(DuesItem... items) {
		when(itemRepository.findNotRemindedOverdue(TODAY)).thenReturn(List.of(items));
	}

	private DuesCampaign campaign(LocalDate dueOn) {
		DuesCampaign campaign = DuesCampaign.open(CLUB_ID, "Học kỳ 1", 50_000, dueOn, UUID.randomUUID(), NOW);
		ReflectionTestUtils.setField(campaign, "id", UUID.randomUUID());
		when(campaignRepository.lockByIdAndClubId(campaign.getId(), CLUB_ID)).thenReturn(Optional.of(campaign));
		return campaign;
	}

	private DuesItem item(DuesCampaign campaign) {
		DuesItem item = DuesItem.snapshot(campaign, UUID.randomUUID(), UUID.randomUUID(), "Nguyễn An", null);
		ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
		when(itemRepository.findByIdAndCampaignId(item.getId(), campaign.getId())).thenReturn(Optional.of(item));
		return item;
	}

}
