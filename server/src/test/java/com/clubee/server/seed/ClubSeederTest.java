package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClubSeederTest {

	@Mock
	private AccountProvisioning accountProvisioning;

	@Mock
	private ClubProvisioning clubProvisioning;

	private ClubSeeder clubSeeder;

	@BeforeEach
	void setUp() {
		clubSeeder = new ClubSeeder(accountProvisioning, clubProvisioning);
	}

	@Test
	void createsEachDemoClubForItsFounder() {
		UUID anh = founder(SeedKeys.EMAIL_ANH);
		UUID tu = founder(SeedKeys.EMAIL_TU);
		UUID tam = founder(SeedKeys.EMAIL_TAM);

		clubSeeder.seed();

		assertThat(clubOf(anh).name()).isEqualTo("CLB Guitar Sinh viên");
		assertThat(clubOf(tu).name()).isEqualTo("CLB Tiếng Anh Giao tiếp");
		assertThat(clubOf(tam).name()).isEqualTo("Đội Tình nguyện Xanh");
	}

	@Test
	void skipsClubsWhoseFounderIsMissing() {
		when(accountProvisioning.findIdByEmail(anyString())).thenReturn(Optional.empty());

		clubSeeder.seed();

		verifyNoInteractions(clubProvisioning);
	}

	@Test
	void stillCreatesOtherClubsWhenOneFounderIsMissing() {
		UUID anh = founder(SeedKeys.EMAIL_ANH);
		when(accountProvisioning.findIdByEmail(SeedKeys.EMAIL_TU)).thenReturn(Optional.empty());
		UUID tam = founder(SeedKeys.EMAIL_TAM);

		clubSeeder.seed();

		assertThat(clubOf(anh).shortName()).isEqualTo("GSV");
		assertThat(clubOf(tam).shortName()).isEqualTo("ĐTN");
		verify(clubProvisioning, times(2)).createIfMissing(any(), any());
	}

	private UUID founder(String email) {
		UUID id = UUID.randomUUID();
		when(accountProvisioning.findIdByEmail(email)).thenReturn(Optional.of(id));
		return id;
	}

	private NewClub clubOf(UUID founderId) {
		ArgumentCaptor<NewClub> club = ArgumentCaptor.forClass(NewClub.class);
		verify(clubProvisioning).createIfMissing(eq(founderId), club.capture());
		return club.getValue();
	}

}
