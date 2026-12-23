package com.clubee.server.modules.notification.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.club.api.ClubStatusChanged;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClubStatusNoticeListenerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private final MembershipQuery membershipQuery = mock(MembershipQuery.class);

	private final Notifier notifier = mock(Notifier.class);

	@ParameterizedTest
	@CsvSource({
		"ACTIVE, SUSPENDED, CLB Âm nhạc tạm ngừng hoạt động",
		"SUSPENDED, ACTIVE, CLB Âm nhạc hoạt động trở lại",
		"SUSPENDED, DISSOLVED, CLB Âm nhạc đã giải thể"})
	void rosterIsToldWithTheReason(String from, String to, String title) {
		MembershipView president = member(MemberStatus.ACTIVE);
		MembershipView onLeave = member(MemberStatus.ON_LEAVE);
		when(membershipQuery.findByStatuses(CLUB_ID, MemberStatus.ROSTER)).thenReturn(List.of(president, onLeave));

		new ClubStatusNoticeListener(membershipQuery, notifier).tellMembers(
			new ClubStatusChanged(CLUB_ID, "CLB Âm nhạc", from, to, "Nghỉ hè dài ngày", president.accountId()));

		verify(notifier).notify(List.of(president.accountId(), onLeave.accountId()), new Notice(CLUB_ID,
			NotificationCategory.MEMBERSHIP, title, "Lý do: Nghỉ hè dài ngày", NotificationTarget.club(CLUB_ID),
			president.accountId()));
	}

	private static MembershipView member(MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, UUID.randomUUID(), status, LocalDate.of(2026, 1, 1));
	}

}
