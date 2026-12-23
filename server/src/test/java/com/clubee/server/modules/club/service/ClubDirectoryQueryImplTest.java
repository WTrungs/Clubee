package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.club.api.ClubBrand;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClubDirectoryQueryImplTest {

	@Test
	void brandDropsTheLogoOnceTheClubIsNotActive() {
		ClubRepository clubRepository = mock(ClubRepository.class);
		ClubDirectoryQueryImpl query = new ClubDirectoryQueryImpl(clubRepository);
		Club club = ClubFixtures.club();
		UUID logoId = UUID.randomUUID();
		club.changeLogo(logoId);
		when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));

		assertThat(query.findBrand(CLUB_ID))
			.hasValue(new ClubBrand("MC", "/api/v1/public/clubs/" + CLUB_ID + "/logo?v=" + logoId));
		club.changeStatus(ClubStatus.SUSPENDED);
		assertThat(query.findBrand(CLUB_ID)).hasValue(new ClubBrand("MC", null));
		assertThat(query.findBrand(UUID.randomUUID())).isEmpty();
	}

}
