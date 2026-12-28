package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.term.api.HandoverAppointees;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class LeaveRules {

	private final StandingPositions positions;

	private final HandoverAppointees appointees;

	private final Clock clock;

	List<String> blockersOf(MembershipRecord member) {
		List<String> blockers = new ArrayList<>();
		List<String> titles = openTitles(member.clubId(), member.accountId());
		if (!titles.isEmpty()) {
			blockers.add("Đang giữ chức vụ thường trực: " + String.join(", ", titles)
				+ ". Cần thu hồi chức vụ trước.");
		}
		if (appointees.includes(member.clubId(), member.accountId())) {
			blockers.add("Có tên trong kết quả bầu của nhiệm kỳ mới.");
		}
		return blockers;
	}

	void requireFree(MembershipRecord member, String fullName) {
		List<String> titles = openTitles(member.clubId(), member.accountId());
		if (!titles.isEmpty()) {
			throw new BusinessException(ErrorCode.HOLDS_STANDING_POSITION, fullName, String.join(", ", titles));
		}
		if (appointees.includes(member.clubId(), member.accountId())) {
			throw new BusinessException(ErrorCode.HANDOVER_APPOINTEE, fullName);
		}
	}

	private List<String> openTitles(UUID clubId, UUID accountId) {
		LocalDate today = LocalDate.now(clock);
		return positions.findOpen(clubId).stream()
			.filter(position -> position.accountId().equals(accountId))
			.map(position -> titleOf(position, today))
			.toList();
	}

	private static String titleOf(StandingPosition position, LocalDate today) {
		return position.startOn().isAfter(today) ? position.title() + " (chưa hiệu lực)" : position.title();
	}

}
