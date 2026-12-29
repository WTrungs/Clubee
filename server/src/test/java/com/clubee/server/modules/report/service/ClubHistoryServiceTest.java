package com.clubee.server.modules.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.JoinedMembershipView;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.report.dto.ClubHistoryEntryResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClubHistoryServiceTest {

	private final UUID accountId = UUID.randomUUID();

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private DepartmentQuery departments;

	@Test
	void latestJoinPerClubWithCurrentClubsFirstThenByName() {
		UUID guitar = UUID.randomUUID();
		UUID anh = UUID.randomUUID();
		UUID chess = UUID.randomUUID();
		UUID gone = UUID.randomUUID();
		UUID mediaId = UUID.randomUUID();
		when(departments.findAll(guitar)).thenReturn(List.of(new ClubDepartment(mediaId, "Truyền thông", false)));
		when(membershipQuery.findJoinedByAccount(accountId)).thenReturn(List.of(
			new JoinedMembershipView(guitar, MemberStatus.LEFT, LocalDate.of(2024, 9, 1), LocalDate.of(2025, 1, 1), null),
			new JoinedMembershipView(guitar, MemberStatus.PROBATION, LocalDate.of(2026, 9, 1), null, mediaId),
			new JoinedMembershipView(anh, MemberStatus.ACTIVE, LocalDate.of(2025, 9, 1), null, null),
			new JoinedMembershipView(chess, MemberStatus.LEFT, LocalDate.of(2023, 9, 1), LocalDate.of(2024, 6, 1), null),
			new JoinedMembershipView(gone, MemberStatus.LEFT, LocalDate.of(2022, 9, 1), LocalDate.of(2023, 6, 1), null)));
		when(clubQuery.namesOf(anyCollection())).thenReturn(Map.of(guitar, "CLB Guitar", anh, "CLB Ảnh",
			chess, "CLB Cờ vua"));

		List<ClubHistoryEntryResponse> rows = new ClubHistoryService(membershipQuery, clubQuery, departments)
			.history(accountId);

		assertThat(rows).extracting(ClubHistoryEntryResponse::clubName)
			.containsExactly("CLB Ảnh", "CLB Guitar", "CLB", "CLB Cờ vua");
		assertThat(rows.get(1).status()).isEqualTo(MemberStatus.PROBATION);
		assertThat(rows.get(1).joinedOn()).isEqualTo(LocalDate.of(2026, 9, 1));
		assertThat(rows.get(3).leftOn()).isEqualTo(LocalDate.of(2024, 6, 1));
		assertThat(rows).extracting(ClubHistoryEntryResponse::departmentName)
			.containsExactly(null, "Truyền thông", null, null);
	}

}
