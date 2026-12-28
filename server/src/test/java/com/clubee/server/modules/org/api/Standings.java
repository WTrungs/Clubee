package com.clubee.server.modules.org.api;

import static org.mockito.Mockito.lenient;

import com.clubee.server.modules.member.api.MemberStatus;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class Standings {

	private static final Set<Permission> BOARD = Arrays.stream(Permission.values()).collect(Collectors.toSet());

	private Standings() {
	}

	public static ClubStanding board(UUID clubId) {
		return new ClubStanding(clubId, MemberStatus.ACTIVE, BOARD);
	}

	public static ClubStanding member(UUID clubId, MemberStatus status) {
		return new ClubStanding(clubId, status, Set.of());
	}

	public static ClubStanding of(UUID clubId, Permission... permissions) {
		return new ClubStanding(clubId, MemberStatus.ACTIVE, Set.of(permissions));
	}

	public static ClubStanding inDepartment(UUID clubId, UUID departmentId, Permission... permissions) {
		return new ClubStanding(clubId, MemberStatus.ACTIVE, Set.of(), Map.of(departmentId, Set.of(permissions)),
			departmentId);
	}

	public static void given(ClubAccess clubAccess, UUID accountId, ClubStanding standing) {
		lenient().when(clubAccess.standingOf(standing.clubId(), accountId)).thenReturn(Optional.of(standing));
	}

	public static void given(ClubAccess clubAccess, UUID clubId, UUID accountId, MemberStatus status, AccessView access) {
		given(clubAccess, accountId, access.isBoardMember() ? board(clubId) : member(clubId, status));
	}

}
