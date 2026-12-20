package com.clubee.server.modules.report.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodOption;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportPeriodService implements ReportPeriodApi {

	static final int CUSTOM_MAX_YEARS = 5;

	static final String CUSTOM = "CUSTOM";

	static final String CUSTOM_LABEL = "Khoảng ngày tự chọn";

	private final ClubQuery clubQuery;

	private final TermApi termApi;

	private final MembershipQuery membershipQuery;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public ReportPeriods periods(UUID clubId) {
		return periodsOf(clubQuery.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND)));
	}

	@Transactional(readOnly = true)
	public ReportPeriods myPeriods(String clubId, UUID accountId) {
		Optional<ClubSnapshot> club = uuid(clubId).flatMap(clubQuery::find)
			.filter(found -> membershipQuery.hasJoined(found.id(), accountId));
		return periodsOf(club.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER)));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ReportRange> resolve(UUID clubId, ReportPeriodQuery query, FieldErrors errors) {
		String period = query.period() == null ? "" : query.period();
		if (CUSTOM.equals(period)) {
			return custom(query, errors);
		}
		if (!List.of(PeriodCalendar.MONTH, PeriodCalendar.SEMESTER, PeriodCalendar.TERM).contains(period)) {
			errors.add("period", "validation.report.period");
			return Optional.empty();
		}
		ReportPeriods periods = periods(clubId);
		List<ReportPeriodOption> options = switch (period) {
			case PeriodCalendar.MONTH -> periods.months();
			case PeriodCalendar.SEMESTER -> periods.semesters();
			default -> periods.terms();
		};
		Optional<ReportRange> range = options.stream()
			.filter(option -> option.key().equals(query.key()))
			.findFirst()
			.map(option -> new ReportRange(option.label(), option.from(), option.to()));
		errors.addIf(range.isEmpty(), "key", "validation.report.key");
		return range;
	}

	private static Optional<ReportRange> custom(ReportPeriodQuery query, FieldErrors errors) {
		Optional<LocalDate> from = date(query.from());
		Optional<LocalDate> to = date(query.to());
		boolean valid = true;
		if (from.isEmpty()) {
			errors.add("from", "validation.report.from");
			valid = false;
		}
		if (to.isEmpty()) {
			errors.add("to", "validation.report.to");
			valid = false;
		}
		else if (from.isPresent() && from.get().isAfter(to.get())) {
			errors.add("to", "validation.report.toBeforeFrom");
			valid = false;
		}
		else if (from.isPresent() && to.get().isAfter(from.get().plusYears(CUSTOM_MAX_YEARS))) {
			errors.add("to", "validation.report.tooLong");
			valid = false;
		}
		return valid ? Optional.of(new ReportRange(CUSTOM_LABEL, from.orElseThrow(), to.orElseThrow()))
			: Optional.empty();
	}

	private ReportPeriods periodsOf(ClubSnapshot club) {
		LocalDate today = LocalDate.now(clock);
		return new ReportPeriods(PeriodCalendar.months(today),
			PeriodCalendar.semesters(clubQuery.financeSettingsOf(club.id()), club.foundedOn(), today),
			PeriodCalendar.terms(termApi.listByClub(club.id()), today));
	}

	private static Optional<UUID> uuid(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		try {
			return Optional.of(UUID.fromString(value.strip()));
		}
		catch (IllegalArgumentException ex) {
			return Optional.empty();
		}
	}

	private static Optional<LocalDate> date(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		try {
			return Optional.of(LocalDate.parse(value.strip()));
		}
		catch (DateTimeParseException ex) {
			return Optional.empty();
		}
	}

}
