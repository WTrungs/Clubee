package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.dto.FundSummaryResponse;
import com.clubee.server.modules.finance.dto.FundTransitionRequest;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FundServiceTest {

	private final UUID treasurerId = UUID.randomUUID();

	private final UUID leadId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final FundEvent spring = event("Hội xuân", Duration.ZERO);

	private final FundEvent summer = event("Trại hè", Duration.ofDays(100));

	private final Fund general = FinanceFixtures.generalFund();

	private final Fund springFund = FinanceFixtures.eventFund(spring.id());

	private final Fund summerFund = FinanceFixtures.eventFund(summer.id());

	@Mock
	private FinanceGate gate;

	@Mock
	private GeneralFunds generalFunds;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private FinanceViews views;

	@Mock
	private FundSettlement settlement;

	private FundService service;

	@BeforeEach
	void setUp() {
		service = new FundService(gate, generalFunds, fundRepository, views,
			FinanceFixtures.fundEvents(spring, summer), settlement);
		givenViewer(FinanceFixtures.viewer(treasurerId, FinanceFixtures.treasurer()));
		givenViewer(FinanceFixtures.eventLead(leadId, spring.id()));
		givenViewer(FinanceFixtures.viewer(memberId, Set.of()));
		when(fundRepository.findByClubId(CLUB_ID)).thenReturn(List.of(springFund, general, summerFund));
		when(fundRepository.lockByIdAndClubId(springFund.getId(), CLUB_ID)).thenReturn(Optional.of(springFund));
		when(views.fundSummary(any(), any(), any())).thenAnswer(invocation -> {
			Fund fund = invocation.getArgument(1);
			return new FundSummaryResponse(fund.getId(), fund.getKind(),
				FundEvents.nameOf(fund, invocation.getArgument(2)), null, fund.getStatus(), 0, 0);
		});
	}

	@Test
	void generalFundComesFirstThenTheLatestEvents() {
		assertThat(namesFor(treasurerId, null, null)).containsExactly("Quỹ chung", "Quỹ Trại hè", "Quỹ Hội xuân");
		assertThat(namesFor(leadId, null, null)).containsExactly("Quỹ chung", "Quỹ Hội xuân");
		assertThat(namesFor(memberId, null, null)).containsExactly("Quỹ chung");
		assertThat(namesFor(treasurerId, "EVENT", "OPEN")).containsExactly("Quỹ Trại hè", "Quỹ Hội xuân");
		assertThat(namesFor(treasurerId, "OTHER", null)).isEmpty();
	}

	@Test
	void settlingChecksFundViewActionPermissionThenVersion() {
		FundTransitionRequest wrong = new FundTransitionRequest("REOPEN", 9L, null);
		FundTransitionRequest stale = new FundTransitionRequest("SETTLE", 9L, null);

		assertThat(refusalOf(treasurerId, UUID.randomUUID(), wrong).getErrorCode())
			.isEqualTo(ErrorCode.FUND_NOT_FOUND);
		assertThat(refusalOf(memberId, springFund.getId(), wrong).getDetailKey())
			.isEqualTo("error.finance.forbidden.viewEventFund");
		assertThat(refusalOf(leadId, springFund.getId(), wrong).getFieldErrorKeys()).containsOnlyKeys("action");
		assertThat(refusalOf(leadId, springFund.getId(), stale).getDetailKey())
			.isEqualTo("error.finance.forbidden.settle");
		assertThat(refusalOf(treasurerId, springFund.getId(), stale).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);
		verify(settlement, never()).settle(any(), any(), any());

		service.transition(CLUB_ID, springFund.getId(), treasurerId, new FundTransitionRequest("SETTLE", 0L, null));
		verify(settlement).settle(any(), any(), any());
	}

	private List<String> namesFor(UUID accountId, String kind, String status) {
		return service.list(CLUB_ID, accountId, kind, status, 0, 20).content().stream()
			.map(FundSummaryResponse::name)
			.toList();
	}

	private BusinessException refusalOf(UUID accountId, UUID fundId, FundTransitionRequest request) {
		return catchThrowableOfType(BusinessException.class,
			() -> service.transition(CLUB_ID, fundId, accountId, request));
	}

	private void givenViewer(FinanceViewer viewer) {
		when(gate.enter(CLUB_ID, viewer.accountId())).thenReturn(viewer);
		when(gate.enterForWrite(CLUB_ID, viewer.accountId())).thenReturn(viewer);
	}

	private static FundEvent event(String name, Duration after) {
		return new FundEvent(UUID.randomUUID(), name, "ENDED",
			Instant.parse("2026-03-01T01:00:00Z").plus(after), true, false);
	}

}
