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
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.ProposeAdvanceRequest;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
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
class AdvanceServiceTest {

	private final UUID leadId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final UUID presidentId = UUID.randomUUID();

	private final UUID eventId = UUID.randomUUID();

	private final UUID runningEventId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	private final Fund cancelledEventFund = FinanceFixtures.eventFund(eventId);

	private final Fund runningEventFund = FinanceFixtures.eventFund(runningEventId);

	@Mock
	private FinanceGate gate;

	@Mock
	private GeneralFunds generalFunds;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private AdvanceRepository advanceRepository;

	@Mock
	private AdvanceViews advanceViews;

	@Mock
	private FinanceViews views;

	@Mock
	private FinanceNotices notices;

	private AdvanceService service;

	@BeforeEach
	void setUp() {
		service = new AdvanceService(gate, generalFunds, fundRepository, advanceRepository, advanceViews, views,
			notices, FinanceFixtures.fundEvents(FinanceFixtures.event(eventId, "Đêm nhạc", "CANCELLED"),
				FinanceFixtures.event(runningEventId, "Workshop", "ONGOING")),
			Clock.fixed(NOW, ClockConfig.ZONE));
		givenViewer(FinanceFixtures.viewer(leadId, Set.of(), FinanceFixtures.departmentLead()));
		givenViewer(FinanceFixtures.viewer(memberId, Set.of()));
		givenViewer(FinanceFixtures.viewer(presidentId, FinanceFixtures.president()));
		when(generalFunds.ensure(CLUB_ID)).thenReturn(fund);
		when(fundRepository.findByIdAndClubId(fund.getId(), CLUB_ID)).thenReturn(Optional.of(fund));
		when(fundRepository.findByClubId(CLUB_ID)).thenReturn(List.of(fund, cancelledEventFund, runningEventFund));
		for (Fund eventFund : List.of(cancelledEventFund, runningEventFund)) {
			when(fundRepository.lockByIdAndClubId(eventFund.getId(), CLUB_ID)).thenReturn(Optional.of(eventFund));
		}
		when(advanceRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(views.people(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return ids.stream().distinct().collect(Collectors.toMap(Function.identity(),
				id -> new PersonRefResponse(id, id.equals(leadId) ? "Nguyễn An" : "Lê Bình")));
		});
	}

	@Test
	void departmentLeadProposesFromGeneralFund() {
		service.propose(CLUB_ID, leadId, new ProposeAdvanceRequest(fund.getId().toString(), 300_000L,
			" Mua loa cho đêm nhạc ", "EQUIPMENT", TODAY.plusDays(14).toString()));

		ArgumentCaptor<Advance> saved = ArgumentCaptor.forClass(Advance.class);
		verify(advanceRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getStatus()).isEqualTo(AdvanceStatus.PROPOSED);
		assertThat(saved.getValue().getPurpose()).isEqualTo("Mua loa cho đêm nhạc");
		assertThat(saved.getValue().getRequesterId()).isEqualTo(leadId);
	}

	@Test
	void proposalChecksFundThenPermissionThenOverdueThenFields() {
		assertThatThrownBy(() -> service.propose(CLUB_ID, leadId, new ProposeAdvanceRequest("x", 0L, "", "FOOD", "")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("fundId"));
		assertThatThrownBy(() -> service.propose(CLUB_ID, memberId, request(0L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);

		Advance late = FinanceFixtures.advance(fund, leadId, 120_000);
		late.approve(presidentId, NOW);
		late.disburse(presidentId, TODAY.minusDays(30), UUID.randomUUID());
		ReflectionTestUtils.setField(late, "settleBy", TODAY.minusDays(1));
		when(advanceRepository.findByClubIdAndRequesterIdAndStatusIn(CLUB_ID, leadId, AdvanceStatus.HELD))
			.thenReturn(List.of(late));
		assertThatThrownBy(() -> service.propose(CLUB_ID, leadId, request(0L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.ADVANCE_OVERDUE);
				assertThat(error.getArgs()).containsExactly("Mua dây đàn cho buổi tập", "120.000 ₫", "17/12/2026");
			});

		when(advanceRepository.findByClubIdAndRequesterIdAndStatusIn(CLUB_ID, leadId, AdvanceStatus.HELD))
			.thenReturn(List.of());
		assertThatThrownBy(() -> service.propose(CLUB_ID, leadId, new ProposeAdvanceRequest(fund.getId().toString(),
			0L, "ngắn", "SPONSORSHIP", TODAY.plusDays(91).toString())))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsOnlyKeys("amount", "purpose", "category", "settleBy"));
		verify(advanceRepository, never()).saveAndFlush(any());
	}

	@Test
	void membersOnlySeeTheirOwnAdvances() {
		Advance mine = FinanceFixtures.advance(fund, leadId, 100_000);
		Advance other = FinanceFixtures.advance(fund, memberId, 50_000);
		when(advanceRepository.findByClubId(CLUB_ID)).thenReturn(List.of(mine, other));

		service.list(CLUB_ID, leadId, new AdvanceFilter(null, null, false, false, null), 0, 20);
		verify(advanceViews).summaries(any(), eq(List.of(mine)));

		service.list(CLUB_ID, presidentId, new AdvanceFilter(null, List.of("PROPOSED"), false, false, "le binh"), 0,
			20);
		verify(advanceViews).summaries(any(), eq(List.of(other)));
	}

	@Test
	void fundFilterNeedsListingRight() {
		when(advanceRepository.existsByFundIdAndRequesterId(fund.getId(), memberId)).thenReturn(false);

		assertThatThrownBy(() -> service.list(CLUB_ID, memberId,
			new AdvanceFilter(fund.getId().toString(), null, false, false, null), 0, 20))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.listAdvances"));
		assertThatThrownBy(() -> service.list(CLUB_ID, memberId,
			new AdvanceFilter(UUID.randomUUID().toString(), null, false, false, null), 0, 20))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.FUND_NOT_FOUND);
	}

	@Test
	void eventLeadProposesFromTheirOwnFundWhichIsLockedFirst() {
		UUID eventLeadId = UUID.randomUUID();
		givenViewer(FinanceFixtures.eventLead(eventLeadId, runningEventId));

		service.propose(CLUB_ID, eventLeadId, request(runningEventFund, 300_000L));

		ArgumentCaptor<Advance> saved = ArgumentCaptor.forClass(Advance.class);
		verify(advanceRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getFundId()).isEqualTo(runningEventFund.getId());
		verify(fundRepository).lockByIdAndClubId(runningEventFund.getId(), CLUB_ID);
		assertThatThrownBy(() -> service.propose(CLUB_ID, leadId, request(runningEventFund, 300_000L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.proposeAdvance"));
	}

	@Test
	void cancelledEventTakesNoNewAdvanceEvenBeforeTheOverdueCheck() {
		Advance late = FinanceFixtures.advance(fund, presidentId, 120_000);
		late.approve(leadId, NOW);
		late.disburse(leadId, TODAY.minusDays(30), UUID.randomUUID());
		ReflectionTestUtils.setField(late, "settleBy", TODAY.minusDays(1));
		when(advanceRepository.findByClubIdAndRequesterIdAndStatusIn(CLUB_ID, presidentId, AdvanceStatus.HELD))
			.thenReturn(List.of(late));

		assertThatThrownBy(() -> service.propose(CLUB_ID, presidentId, request(cancelledEventFund, 0L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.EVENT_CANCELLED);
				assertThat(error.getDetailKey()).isEqualTo("error.finance.advance.eventCancelled");
			});

		cancelledEventFund.settle(presidentId, NOW);
		assertThatThrownBy(() -> service.propose(CLUB_ID, presidentId, request(cancelledEventFund, 0L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.FUND_SETTLED);
	}

	@Test
	void eventLeadSeesEveryAdvanceOfTheirFundOnly() {
		UUID eventLeadId = UUID.randomUUID();
		givenViewer(FinanceFixtures.eventLead(eventLeadId, runningEventId));
		Advance ofEvent = FinanceFixtures.advance(runningEventFund, memberId, 100_000);
		Advance general = FinanceFixtures.advance(fund, memberId, 50_000);
		when(advanceRepository.findByClubId(CLUB_ID)).thenReturn(List.of(ofEvent, general));

		service.list(CLUB_ID, eventLeadId, new AdvanceFilter(null, null, false, false, null), 0, 20);

		verify(advanceViews).summaries(any(), eq(List.of(ofEvent)));
	}

	private ProposeAdvanceRequest request(Fund target, long amount) {
		return new ProposeAdvanceRequest(target.getId().toString(), amount, "Mua loa cho đêm nhạc", "EQUIPMENT",
			TODAY.plusDays(7).toString());
	}

	private ProposeAdvanceRequest request(long amount) {
		return new ProposeAdvanceRequest(fund.getId().toString(), amount, "Mua loa cho đêm nhạc", "EQUIPMENT",
			TODAY.plusDays(7).toString());
	}

	private void givenViewer(FinanceViewer viewer) {
		when(gate.enter(eq(CLUB_ID), eq(viewer.accountId()))).thenReturn(viewer);
		when(gate.enterForWrite(eq(CLUB_ID), eq(viewer.accountId()))).thenReturn(viewer);
	}

}
