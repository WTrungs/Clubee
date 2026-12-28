package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.DepartmentStintEntry;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipStatusEntry;
import com.clubee.server.modules.org.dto.PersonnelChangeResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MembershipChangeFeedTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID MEMBERSHIP = UUID.randomUUID();

	private static final PersonName PERSON = new PersonName(UUID.randomUUID(), "Trần Văn Mẫu");

	private static final PersonName MANAGER = new PersonName(UUID.randomUUID(), "Lê Thị Mẫu");

	private static final Instant START = Instant.parse("2026-03-01T18:00:00Z");

	private final MembershipRecords records = mock(MembershipRecords.class);

	private final MembershipChangeFeed feed = new MembershipChangeFeed(records);

	@Test
	void namesEachStatusChangeAndSkipsJoinRequests() {
		when(records.statusHistoryOfClub(CLUB)).thenReturn(List.of(
			change(6, MANAGER, MemberStatus.ACTIVE, MemberStatus.LEFT),
			change(5, PERSON, MemberStatus.ACTIVE, MemberStatus.LEFT),
			change(4, MANAGER, MemberStatus.ON_LEAVE, MemberStatus.ACTIVE),
			change(3, MANAGER, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE),
			change(2, MANAGER, MemberStatus.PROBATION, MemberStatus.ACTIVE),
			change(1, MANAGER, MemberStatus.PENDING, MemberStatus.PROBATION),
			change(1, MANAGER, MemberStatus.PENDING, MemberStatus.LEFT),
			change(0, PERSON, null, MemberStatus.PENDING)));

		assertThat(feed.of(CLUB))
			.extracting(PersonnelChangeResponse::kind, PersonnelChangeResponse::before, PersonnelChangeResponse::after)
			.containsExactly(
				tuple("REMOVED", "Chính thức", "Đã rời"),
				tuple("RESIGN", "Chính thức", "Đã rời"),
				tuple("RETURN", "Tạm nghỉ", "Chính thức"),
				tuple("ON_LEAVE", "Chính thức", "Tạm nghỉ"),
				tuple("CONFIRM", "Thử việc", "Chính thức"),
				tuple("JOIN", null, "Thử việc"));
	}

	@Test
	void datesStatusChangesInVietnamTime() {
		when(records.statusHistoryOfClub(CLUB))
			.thenReturn(List.of(change(0, MANAGER, MemberStatus.PENDING, MemberStatus.ACTIVE)));

		assertThat(feed.of(CLUB)).singleElement()
			.satisfies(change -> assertThat(change.effectiveOn()).isEqualTo(LocalDate.of(2026, 3, 2)));
	}

	@Test
	void turnsDepartmentStintsIntoTransfers() {
		when(records.statusHistoryOfClub(CLUB))
			.thenReturn(List.of(change(0, MANAGER, MemberStatus.PENDING, MemberStatus.ACTIVE)));
		when(records.departmentHistoryOfClub(CLUB))
			.thenReturn(List.of(stint(2, "Truyền thông"), stint(1, "Hậu cần"), stint(0, "Chuyên môn")));

		assertThat(feed.of(CLUB)).filteredOn(change -> change.kind().equals("TRANSFER"))
			.extracting(PersonnelChangeResponse::before, PersonnelChangeResponse::after)
			.containsExactly(tuple("Chuyên môn", "Hậu cần"), tuple("Hậu cần", "Truyền thông"));
	}

	@Test
	void firstDepartmentAfterJoiningWithoutOneIsATransfer() {
		when(records.statusHistoryOfClub(CLUB)).thenReturn(List.of(change(0, PERSON, null, MemberStatus.ACTIVE)));
		when(records.departmentHistoryOfClub(CLUB)).thenReturn(List.of(stint(3, "Hậu cần")));

		assertThat(feed.of(CLUB)).filteredOn(change -> change.kind().equals("TRANSFER"))
			.extracting(PersonnelChangeResponse::before, PersonnelChangeResponse::after)
			.containsExactly(tuple(null, "Hậu cần"));
	}

	private static MembershipStatusEntry change(int day, PersonName actor, MemberStatus from, MemberStatus to) {
		return new MembershipStatusEntry(UUID.randomUUID(), MEMBERSHIP, START.plusSeconds(day * 86_400L), PERSON, actor,
			from, to, null);
	}

	private static DepartmentStintEntry stint(int day, String department) {
		return new DepartmentStintEntry(UUID.randomUUID(), MEMBERSHIP, PERSON,
			new MainDepartment(UUID.randomUUID(), department), LocalDate.of(2026, 3, 2).plusDays(day), null, MANAGER,
			START.plusSeconds(day * 86_400L));
	}

}
