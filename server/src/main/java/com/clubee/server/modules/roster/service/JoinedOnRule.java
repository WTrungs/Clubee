package com.clubee.server.modules.roster.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.common.text.QueryParams;
import java.time.LocalDate;
import java.util.Optional;

record JoinedOnRule(LocalDate today, LocalDate foundedOn, LocalDate previousLeftOn, LocalDate firstPositionOn) {

	Optional<String> violation(String value) {
		Optional<LocalDate> parsed = QueryParams.date(value);
		if (parsed.isEmpty()) {
			return Optional.of("Ngày gia nhập không hợp lệ.");
		}
		LocalDate joinedOn = parsed.get();
		if (joinedOn.isAfter(today)) {
			return Optional.of("Ngày gia nhập không được sau hôm nay.");
		}
		if (joinedOn.isBefore(foundedOn)) {
			return Optional.of("Ngày gia nhập không được trước ngày thành lập CLB (" + DateText.date(foundedOn) + ").");
		}
		if (previousLeftOn != null && joinedOn.isBefore(previousLeftOn)) {
			return Optional.of("Ngày gia nhập phải từ ngày rời CLB lần trước (" + DateText.date(previousLeftOn) + ").");
		}
		if (firstPositionOn != null && joinedOn.isAfter(firstPositionOn)) {
			return Optional.of("Ngày gia nhập không được sau ngày bắt đầu chức vụ đầu tiên ("
				+ DateText.date(firstPositionOn) + ").");
		}
		return Optional.empty();
	}

}
