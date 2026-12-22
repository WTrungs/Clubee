package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.dto.ClubDirectoryEntryResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

@ExtendWith(MockitoExtension.class)
class ClubDirectoryServiceTest {

	private static final String LOGO_URL = "/api/v1/public/clubs/" + CLUB_ID + "/logo?v=";

	private static final String COVER_URL = "/api/v1/public/clubs/" + CLUB_ID + "/cover?v=";

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@InjectMocks
	private ClubDirectoryService service;

	private final Club club = ClubFixtures.club();

	private final UUID logoId = UUID.randomUUID();

	private final UUID coverId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		club.changeLogo(logoId);
		club.changeCover(coverId);
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));
		lenient().when(clubRepository.searchDirectory(any(), any(), any(), any()))
			.thenReturn(new PageImpl<>(List.of(club)));
	}

	@Test
	void directoryHidesImagesOfSuspendedClubFromOutsiders() {
		assertImages(entrySeenAs(null), true);

		club.changeStatus(ClubStatus.SUSPENDED);

		assertImages(entrySeenAs(null), false);
		assertImages(entrySeenAs(MemberStatus.PENDING), false);
		assertImages(entrySeenAs(MemberStatus.ACTIVE), true);
	}

	@Test
	void publicProfileOnlyShowsActiveClubs() {
		assertThat(service.publicProfile(CLUB_ID).logoUrl()).isEqualTo(LOGO_URL + logoId);

		club.changeStatus(ClubStatus.SUSPENDED);

		assertThatThrownBy(() -> service.publicProfile(CLUB_ID)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_NOT_FOUND));
	}

	private ClubDirectoryEntryResponse entrySeenAs(MemberStatus status) {
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID))
			.thenReturn(status == null ? List.of() : List.of(ClubFixtures.membership(status)));
		return service.directory(ACCOUNT_ID, null, 0, 12).content().getFirst();
	}

	private void assertImages(ClubDirectoryEntryResponse entry, boolean shown) {
		assertThat(entry.logoUrl()).isEqualTo(shown ? LOGO_URL + logoId : null);
		assertThat(entry.coverUrl()).isEqualTo(shown ? COVER_URL + coverId : null);
	}

}
