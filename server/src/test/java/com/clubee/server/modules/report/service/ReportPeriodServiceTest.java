package com.clubee.server.modules.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
class ReportPeriodServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private final TermView term = new TermView(UUID.randomUUID(), CLUB_ID, "Nhiệm kỳ 2026–2027",
		LocalDate.of(2026, 9, 1), null, TermStatus.RUNNING);

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private TermApi termApi;

	@Mock
	private MembershipQuery membershipQuery;

	private ReportPeriodService service;

	@BeforeEach
	void setUp() {
		service = new ReportPeriodService(clubQuery, termApi, membershipQuery,
			Clock.fixed(Instant.parse("2026-12-18T03:00:00Z"), ClockConfig.ZONE));
		when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(new ClubSnapshot(CLUB_ID, "CLB Guitar",
			LocalDate.of(2025, 10, 15), false)));
		when(clubQuery.financeSettingsOf(CLUB_ID)).thenReturn(new ClubFinanceSettings(200_000, 14, "09-01", "02-01",
			null));
		when(termApi.listByClub(CLUB_ID)).thenReturn(List.of(term));
		when(membershipQuery.hasJoined(CLUB_ID, MEMBER_ID)).thenReturn(true);
	}

	@Test
	void periodsCombineMonthsSemestersAndTerms() {
		ReportPeriods periods = service.periods(CLUB_ID);

		assertThat(periods.months()).hasSize(12);
		assertThat(periods.semesters()).extracting(option -> option.key())
			.containsExactly("2026-S1", "2025-S2", "2025-S1");
		assertThat(periods.terms()).singleElement().satisfies(option -> {
			assertThat(option.key()).isEqualTo(term.id().toString());
			assertThat(option.to()).isEqualTo(LocalDate.of(2026, 12, 18));
		});
	}

	@Test
	void unknownClubIsNotFound() {
		UUID other = UUID.randomUUID();

		assertThatThrownBy(() -> service.periods(other))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_NOT_FOUND));
	}

	@Test
	void myPeriodsNeedSomeoneWhoHasJoined() {
		assertThat(service.myPeriods(CLUB_ID.toString(), MEMBER_ID).months()).hasSize(12);

		for (String clubId : new String[] { CLUB_ID.toString(), "khong-phai-uuid", null,
			UUID.randomUUID().toString() }) {
			UUID outsider = UUID.randomUUID();
			assertThatThrownBy(() -> service.myPeriods(clubId, outsider))
				.isInstanceOfSatisfying(BusinessException.class,
					error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER));
		}
	}

	@Test
	void keysResolveToRangesFromTheList() {
		assertThat(service.resolve(CLUB_ID, new ReportPeriodQuery("MONTH", "2026-02", null, null)))
			.isEqualTo(new ReportRange("Tháng 02/2026", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)));
		assertThat(service.resolve(CLUB_ID, new ReportPeriodQuery("SEMESTER", "2025-S2", null, null)).to())
			.isEqualTo(LocalDate.of(2026, 8, 31));
		assertThat(service.resolve(CLUB_ID, new ReportPeriodQuery("TERM", term.id().toString(), null, null)).label())
			.isEqualTo("Nhiệm kỳ 2026–2027");
		assertThat(service.resolve(CLUB_ID, new ReportPeriodQuery("CUSTOM", null, "2021-01-01", "2026-01-01")))
			.isEqualTo(new ReportRange("Khoảng ngày tự chọn", LocalDate.of(2021, 1, 1), LocalDate.of(2026, 1, 1)));
	}

	@Test
	void invalidPeriodsAreReportedPerField() {
		assertThat(errorsOf(new ReportPeriodQuery(null, null, null, null)))
			.containsExactlyEntriesOf(Map.of("period", "validation.report.period"));
		assertThat(errorsOf(new ReportPeriodQuery("MONTH", "2024-01", null, null)))
			.containsExactlyEntriesOf(Map.of("key", "validation.report.key"));
		assertThat(errorsOf(new ReportPeriodQuery("CUSTOM", null, "ngay", null)))
			.containsOnlyKeys("from", "to");
		assertThat(errorsOf(new ReportPeriodQuery("CUSTOM", null, "2026-12-31", "2026-01-01")))
			.containsEntry("to", "validation.report.toBeforeFrom");
		assertThat(errorsOf(new ReportPeriodQuery("CUSTOM", null, "2020-01-01", "2025-01-02")))
			.containsEntry("to", "validation.report.tooLong");
	}

	@Test
	void collectingFormLeavesOtherFieldErrorsToTheCaller() {
		FieldErrors errors = new FieldErrors().add("category", "validation.finance.report.category");

		Optional<ReportRange> range = service.resolve(CLUB_ID, new ReportPeriodQuery("CUSTOM", null, "2026-01-01",
			"2026-01-31"), errors);

		assertThat(range).isPresent();
		assertThatThrownBy(errors::throwIfAny)
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("category"));
	}

	private Map<String, String> errorsOf(ReportPeriodQuery query) {
		try {
			service.resolve(CLUB_ID, query);
		}
		catch (BusinessException error) {
			assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
			return error.getFieldErrorKeys();
		}
		throw new AssertionError("Không có lỗi kỳ");
	}

}
