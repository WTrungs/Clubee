package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

final class ClubFixtures {

	static final UUID CLUB_ID = UUID.randomUUID();

	static final UUID ACCOUNT_ID = UUID.randomUUID();

	static final LocalDate TODAY = LocalDate.of(2026, 3, 1);

	static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-01T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));

	static final AccessView BOARD = new AccessView(Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"),
		Set.of(PermissionKey.CONFIGURE_CLUB), Set.of("CLB-01", "CLB-02", "CLB-03"));

	private ClubFixtures() {
	}

	static Club club() {
		Club club = Club.found("CLB Âm nhạc", "MC", "Nghệ thuật", "Sinh hoạt âm nhạc hằng tuần.", TODAY);
		ReflectionTestUtils.setField(club, "id", CLUB_ID);
		ReflectionTestUtils.setField(club, "version", 3L);
		return club;
	}

	static MembershipView membership(MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, ACCOUNT_ID, status, TODAY);
	}

}
