package com.clubee.server.modules.report.api;

import com.clubee.server.common.exception.FieldErrors;
import java.util.Optional;
import java.util.UUID;

public interface ReportPeriodApi {

	ReportPeriods periods(UUID clubId);

	Optional<ReportRange> resolve(UUID clubId, ReportPeriodQuery query, FieldErrors errors);

	default ReportRange resolve(UUID clubId, ReportPeriodQuery query) {
		FieldErrors errors = new FieldErrors();
		Optional<ReportRange> range = resolve(clubId, query, errors);
		errors.throwIfAny();
		return range.orElseThrow();
	}

}
