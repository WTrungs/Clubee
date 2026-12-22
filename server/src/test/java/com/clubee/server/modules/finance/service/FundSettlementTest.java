package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundStatus;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FundSettlementTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final UUID treasurerId = UUID.randomUUID();

	private final UUID eventId = UUID.randomUUID();

	private final UUID danceClubId = UUID.randomUUID();

	private final UUID mediaClubId = UUID.randomUUID();

	private final Fund general = FinanceFixtures.generalFund();

	private final Fund fund = FinanceFixtures.eventFund(eventId);

	private final FinanceViewer treasurer = FinanceFixtures.viewer(treasurerId, FinanceFixtures.treasurer());

	private final List<FinanceTransaction> recorded = new ArrayList<>();

	@Mock
	private GeneralFunds generalFunds;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private AdvanceRepository advanceRepository;

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private FinanceAudit financeAudit;

	@Mock
	private FinanceNotices notices;

	@BeforeEach
	void setUp() {
		when(generalFunds.ensure(CLUB_ID)).thenReturn(general);
		when(clubQuery.namesOf(anyCollection()))
			.thenReturn(Map.of(danceClubId, "CLB Nhảy", mediaClubId, "CLB Truyền thông"));
		when(transactionRepository.saveAndFlush(any())).thenAnswer(invocation -> {
			recorded.add(invocation.getArgument(0));
			return invocation.getArgument(0);
		});
		when(fundRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(900_000L);
	}

	@Test
	void sharesAreSpentFirstAndTheRestGoesToTheGeneralFund() {
		Fund settled = settlement("ENDED").settle(treasurer, fund, shares(share(danceClubId, 300_000, " Công hậu cần "),
			share(mediaClubId, 100_000, "")));

		assertThat(recorded).extracting(FinanceTransaction::getAmount).containsExactly(300_000L, 100_000L, 500_000L);
		assertThat(recorded).extracting(FinanceTransaction::getDescription).containsExactly(
			"Chia cho CLB Nhảy khi quyết toán: Công hậu cần", "Chia cho CLB Truyền thông khi quyết toán",
			"Quyết toán Quỹ Đêm nhạc: chuyển số dư về Quỹ chung");
		assertThat(recorded).allSatisfy(row -> {
			assertThat(row.getStatus()).isEqualTo(TransactionStatus.POSTED);
			assertThat(row.getFundId()).isEqualTo(fund.getId());
			assertThat(row.getPosterId()).isEqualTo(treasurerId);
			assertThat(row.getOccurredOn()).isEqualTo(TODAY);
			verify(financeAudit).created(row, fund, treasurerId);
		});
		assertThat(recorded.getFirst().getType()).isEqualTo(TransactionType.EXPENSE);
		assertThat(recorded.getFirst().getCategory()).isEqualTo(FinanceCategory.CO_HOST_SHARE);
		assertThat(recorded.getLast().getType()).isEqualTo(TransactionType.TRANSFER);
		assertThat(recorded.getLast().getCategory()).isEqualTo(FinanceCategory.FUND_TRANSFER);
		assertThat(recorded.getLast().getTargetFundId()).isEqualTo(general.getId());
		assertThat(settled.getStatus()).isEqualTo(FundStatus.SETTLED);
		assertThat(settled.getSettledBy()).isEqualTo(treasurerId);
		assertThat(settled.getSettledAt()).isEqualTo(NOW);
		verify(notices).shareReceived(danceClubId,
			"CLB Guitar chia 300.000 đ cho CLB bạn khi quyết toán Đêm nhạc", "Công hậu cần", treasurerId);
		verify(notices).shareReceived(mediaClubId,
			"CLB Guitar chia 100.000 đ cho CLB bạn khi quyết toán Đêm nhạc", "", treasurerId);
	}

	@Test
	void theWholeBalanceMayBeShared() {
		settlement("CANCELLED").settle(treasurer, fund, shares(share(danceClubId, 900_000, null)));

		assertThat(recorded).singleElement()
			.satisfies(row -> assertThat(row.getCategory()).isEqualTo(FinanceCategory.CO_HOST_SHARE));
		assertThat(fund.isOpen()).isFalse();
	}

	@Test
	void emptyFundIsSettledWithoutAnyTransaction() {
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(0L);

		settlement("ENDED").settle(treasurer, fund, null);

		assertThat(recorded).isEmpty();
		assertThat(fund.isOpen()).isFalse();
		verifyNoInteractions(notices, financeAudit);
	}

	@Test
	void conditionsAreCheckedInTheOrderOfTheSpec() {
		JsonNode bad = shares(share(CLUB_ID, 0, null));
		when(advanceRepository.countByFundIdAndStatusIn(any(), eq(AdvanceStatus.OPEN))).thenReturn(2L);
		when(transactionRepository.countByFundIdAndStatusIn(any(), eq(TransactionStatus.PENDING))).thenReturn(3L);

		assertRefusal("ENDED", general, bad, ErrorCode.INVALID_TRANSITION, "error.finance.settle.generalFund");
		assertRefusal("ONGOING", fund, bad, ErrorCode.INVALID_TRANSITION, "error.finance.settle.eventRunning");
		assertThat(assertRefusal("ENDED", fund, bad, ErrorCode.FUND_HAS_OPEN_ADVANCES, null).getArgs())
			.containsExactly("2");

		when(advanceRepository.countByFundIdAndStatusIn(any(), eq(AdvanceStatus.OPEN))).thenReturn(0L);
		assertThat(assertRefusal("CANCELLED", fund, bad, ErrorCode.FUND_HAS_PENDING, null).getArgs())
			.containsExactly("3");

		when(transactionRepository.countByFundIdAndStatusIn(any(), eq(TransactionStatus.PENDING))).thenReturn(0L);
		assertRefusal("ENDED", fund, bad, ErrorCode.VALIDATION, null);

		fund.settle(treasurerId, NOW);
		assertRefusal("ONGOING", fund, bad, ErrorCode.FUND_SETTLED, "error.finance.settle.done");
		assertThat(recorded).isEmpty();
	}

	@Test
	void sharesAreValidatedPerField() {
		assertThat(assertRefusal("ENDED", fund, JSON.readTree("{}"), ErrorCode.VALIDATION, null).getFieldErrorKeys())
			.containsOnly(Map.entry("shares", "validation.finance.shares.invalid"));

		BusinessException refusal = assertRefusal("ENDED", fund, shares(
			share(danceClubId, 100_000, null), share(danceClubId, 100_000, null), share(CLUB_ID, 100_000, null),
			share(mediaClubId, 0, "x".repeat(201))), ErrorCode.VALIDATION, null);
		assertThat(refusal.getFieldErrorKeys()).containsOnly(
			Map.entry("shares[1].clubId", "validation.finance.shares.duplicate"),
			Map.entry("shares[2].clubId", "validation.finance.shares.club"),
			Map.entry("shares[3].amount", "validation.finance.shares.amount"),
			Map.entry("shares[3].note", "validation.finance.shares.note"));
		for (String amount : List.of("1.5", "\"100000\"", "null", "-1", "99999999999999999999")) {
			assertThat(assertRefusal("ENDED", fund,
				JSON.readTree("[{\"clubId\":\"" + danceClubId + "\",\"amount\":" + amount + "}]"),
				ErrorCode.VALIDATION, null).getFieldErrorKeys()).containsOnlyKeys("shares[0].amount");
		}
		assertThat(assertRefusal("ENDED", fund, JSON.readTree("[null]"), ErrorCode.VALIDATION, null)
			.getFieldErrorKeys()).containsOnlyKeys("shares[0].clubId", "shares[0].amount");
		assertThat(fund.isOpen()).isTrue();
	}

	@Test
	void sharesCannotExceedTheBalance() {
		BusinessException refusal = assertRefusal("ENDED", fund,
			shares(share(danceClubId, 600_000, null), share(mediaClubId, 300_001, null)),
			ErrorCode.SHARE_EXCEEDS_BALANCE, null);

		assertThat(refusal.getArgs()).containsExactly("900.001 ₫", "900.000 ₫");
		assertThat(refusal.getFieldErrorKeys()).containsOnly(Map.entry("shares", "Số dư còn 900.000 ₫."));
		assertRefusal("ENDED", fund,
			shares(share(danceClubId, Long.MAX_VALUE, null), share(mediaClubId, Long.MAX_VALUE, null)),
			ErrorCode.SHARE_EXCEEDS_BALANCE, null);
		assertThat(recorded).isEmpty();
		verify(fundRepository, never()).saveAndFlush(any());
	}

	private BusinessException assertRefusal(String eventStatus, Fund target, JsonNode shares, ErrorCode code,
		String detailKey) {
		BusinessException refusal = catchThrowableOfType(BusinessException.class,
			() -> settlement(eventStatus).settle(treasurer, target, shares));
		assertThat(refusal.getErrorCode()).isEqualTo(code);
		if (detailKey != null) {
			assertThat(refusal.getDetailKey()).isEqualTo(detailKey);
		}
		return refusal;
	}

	private FundSettlement settlement(String eventStatus) {
		return new FundSettlement(generalFunds, fundRepository, transactionRepository, advanceRepository,
			FinanceFixtures.fundEvents(clubQuery, List.of(danceClubId, mediaClubId),
				FinanceFixtures.event(eventId, "Đêm nhạc", eventStatus)),
			financeAudit, notices, Clock.fixed(NOW, ClockConfig.ZONE));
	}

	private static String share(UUID clubId, long amount, String note) {
		return "{\"clubId\":\"" + clubId + "\",\"amount\":" + amount
			+ (note == null ? "" : ",\"note\":\"" + note + "\"") + "}";
	}

	private static JsonNode shares(String... shares) {
		return JSON.readTree("[" + String.join(",", shares) + "]");
	}

}
